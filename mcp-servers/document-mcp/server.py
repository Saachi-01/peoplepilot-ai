import sys
from pathlib import Path
from typing import Literal
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient, McpToolResponse  # noqa: E402


class GenerateDocumentInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    template_name: Literal["OFFER_LETTER", "ONBOARDING_CHECKLIST", "EXIT_SUMMARY"]
    employee_name: str = Field(..., min_length=2)


class UploadDocumentInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    document_type: str = Field(..., min_length=2)
    file_name: str = Field(..., min_length=3)
    idempotency_key: str = Field(..., min_length=4)


class RetrieveDocumentInput(BaseModel):
    context: CallerContext
    employee_id: UUID


class ClassifyDocumentInput(BaseModel):
    context: CallerContext
    file_name: str = Field(..., min_length=3)
    extracted_text: str = Field(..., min_length=1, max_length=5000)


class DocumentStatusInput(BaseModel):
    context: CallerContext
    employee_id: UUID


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("document-mcp")
    backend = client or McpBackendClient("document-mcp")

    @mcp.tool(description="Generate a structured HR document template draft (non-binding).")
    def generate_document(args: GenerateDocumentInput) -> dict:
        err = backend.verify_client_auth(args.context)
        if err is not None:
            return err.model_dump()
        return McpToolResponse(
            ok=True,
            status="SUCCESS",
            data={
                "employeeId": str(args.employee_id),
                "template": args.template_name,
                "contentPreview": f"[{args.template_name} DRAFT] Prepared for {args.employee_name}.",
                "providerMode": "MOCK_DEMO_DOCUMENT_GENERATOR",
            },
        ).model_dump()

    @mcp.tool(description="Register or guide multipart document upload for an employee.")
    def upload_document(args: UploadDocumentInput) -> dict:
        err = backend.verify_client_auth(args.context)
        if err is not None:
            return err.model_dump()
        # Verify employee access via authorized backend endpoint before acknowledging upload metadata
        check = backend.call(args.context, "upload_document_access_check", "GET", f"/internal/mcp/hr/employees/{args.employee_id}")
        if not check["ok"]:
            return check
        return McpToolResponse(
            ok=True,
            status="SUCCESS",
            data={
                "employeeId": str(args.employee_id),
                "documentType": args.document_type,
                "fileName": args.file_name,
                "uploadEndpoint": "/api/documents/upload",
            },
            idempotency_key=args.idempotency_key,
        ).model_dump()

    @mcp.tool(description="Retrieve document metadata visible to caller for an employee.")
    def retrieve_document(args: RetrieveDocumentInput) -> dict:
        return backend.call(args.context, "retrieve_document", "GET", f"/internal/mcp/documents/employee/{args.employee_id}")

    @mcp.tool(description="Classify document text safely without claiming legal identity verification.")
    def classify_document(args: ClassifyDocumentInput) -> dict:
        err = backend.verify_client_auth(args.context)
        if err is not None:
            return err.model_dump()
        text_low = args.extracted_text.lower()
        name_low = args.file_name.lower()
        if "passport" in text_low or "aadhaar" in text_low or "id" in name_low:
            doc_type = "GOVERNMENT_ID"
        elif "tax" in text_low or "pan" in text_low or "w-4" in text_low:
            doc_type = "TAX_FORM"
        elif "offer" in text_low or "compensation" in text_low:
            doc_type = "OFFER_LETTER"
        else:
            doc_type = "OTHER"

        return McpToolResponse(
            ok=True,
            status="SUCCESS",
            data={
                "classifiedType": doc_type,
                "legalIdentityVerified": False,
                "requiresHumanReview": True,
            },
        ).model_dump()

    @mcp.tool(description="Get verification status of documents for an employee.")
    def get_document_status(args: DocumentStatusInput) -> dict:
        return backend.call(args.context, "get_document_status", "GET", f"/internal/mcp/documents/employee/{args.employee_id}")

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
