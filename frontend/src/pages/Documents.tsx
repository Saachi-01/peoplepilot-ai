import { useState } from 'react';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { CheckCircle2, Download, FileText, ShieldAlert, Upload } from 'lucide-react';
import { approvalApi, documentApi } from '@/services/workflowService';
import { employeeService } from '@/services/employeeService';
import { ApiClientError } from '@/services/apiClient';
import { useAuth } from '@/store/AuthContext';
import { formatFileSize, humanizeLabel } from '@/utils/format';
import type { DocumentStatus, DocumentType } from '@/types/api';
import { Avatar } from '@/components/ui/Avatar';
import { Button } from '@/components/ui/Button';
import { Card } from '@/components/ui/Card';
import { Badge } from '@/components/ui/Badge';
import { Modal } from '@/components/ui/Modal';
import { Input, Select } from '@/components/ui/Input';

function docTone(status: DocumentStatus) {
  switch (status) {
    case 'VERIFIED':
      return 'emerald';
    case 'OVERRIDDEN':
      return 'violet';
    case 'REJECTED':
      return 'rose';
    default:
      return 'blue';
  }
}

export function Documents() {
  const { hasAnyRole } = useAuth();
  const queryClient = useQueryClient();
  const isHr = hasAnyRole(['SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER']);

  const [uploadOpen, setUploadOpen] = useState(false);
  const [employeeId, setEmployeeId] = useState('');
  const [documentType, setDocumentType] = useState<DocumentType>('GOVERNMENT_ID');
  const [file, setFile] = useState<File | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const docsQuery = useQuery({
    queryKey: ['documents'],
    queryFn: documentApi.list,
  });

  const employeesQuery = useQuery({
    queryKey: ['employees-for-docs'],
    queryFn: () => employeeService.list({ size: 100 }),
  });

  const invalidate = () => queryClient.invalidateQueries({ queryKey: ['documents'] });

  const uploadMutation = useMutation({
    mutationFn: () => documentApi.upload(employeeId, documentType, file!),
    onSuccess: () => {
      setError(null);
      setNotice('Document uploaded and SHA-256 checksum verified.');
      setUploadOpen(false);
      setFile(null);
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Upload failed'),
  });

  const reviewMutation = useMutation({
    mutationFn: ({ id, status, version }: { id: string; status: DocumentStatus; version: number }) =>
      documentApi.review(id, status, version),
    onSuccess: () => {
      setError(null);
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Review failed'),
  });

  const requestOverrideApprovalMutation = useMutation({
    mutationFn: (docId: string) =>
      approvalApi.create({
        actionType: 'DOCUMENT_STATUS_OVERRIDE',
        targetEntityType: 'EMPLOYEE_DOCUMENT',
        targetEntityId: docId,
        reason: 'HR requested status override for employee document',
      }),
    onSuccess: () => {
      setError(null);
      setNotice('Override approval requested. Approve it on the Approvals page before applying override.');
      queryClient.invalidateQueries({ queryKey: ['approvals'] });
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Failed to request approval'),
  });

  const applyOverrideMutation = useMutation({
    mutationFn: ({ id, version }: { id: string; version: number }) =>
      documentApi.overrideStatus(id, 'OVERRIDDEN', version, 'Approved status override'),
    onSuccess: () => {
      setError(null);
      setNotice('Document status overridden.');
      invalidate();
    },
    onError: (err) => setError(err instanceof ApiClientError ? err.message : 'Override blocked'),
  });

  const docs = docsQuery.data ?? [];
  const employees = employeesQuery.data?.items ?? [];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Employee Documents</h1>
          <p className="text-sm text-slate-500">
            Verify onboarding IDs, tax forms, and offer letters with checksum validation.
          </p>
        </div>
        <Button
          onClick={() => {
            setError(null);
            if (!employeeId && employees.length === 1) {
              setEmployeeId(employees[0].id);
            }
            setUploadOpen(true);
          }}
        >
          <Upload className="h-4 w-4" />
          Upload Document
        </Button>
      </div>

      {error && (
        <div role="alert" className="rounded-xl border border-rose-200 bg-rose-50 px-4 py-3 text-sm text-rose-700">
          {error}
        </div>
      )}
      {notice && (
        <div className="rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-700">
          {notice}
        </div>
      )}

      <Card className="overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-100 bg-slate-50/80 text-xs text-slate-500">
              <tr>
                <th scope="col" className="px-5 py-3.5 font-medium">Employee</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Document</th>
                <th scope="col" className="px-5 py-3.5 font-medium">Verification</th>
                <th scope="col" className="px-5 py-3.5 text-right font-medium">Actions</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {docsQuery.isLoading ? (
                <tr>
                  <td colSpan={4} className="px-5 py-8 text-center text-slate-400">
                    Loading documents...
                  </td>
                </tr>
              ) : docs.length === 0 ? (
                <tr>
                  <td colSpan={4} className="px-5 py-8 text-center text-slate-400">
                    No documents uploaded yet.
                  </td>
                </tr>
              ) : (
                docs.map((doc) => (
                  <tr key={doc.id} className="hover:bg-slate-50/60">
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-3">
                        <Avatar name={doc.employeeName} size="sm" />
                        <div>
                          <div className="font-medium text-slate-900">{doc.employeeName}</div>
                          <div className="font-mono text-xs text-slate-500">{doc.employeeCode}</div>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-2 font-medium text-slate-800">
                        <FileText className="h-4 w-4 text-blue-600 shrink-0" />
                        <span>{humanizeLabel(doc.documentType)}</span>
                      </div>
                      <div className="mt-0.5 text-xs text-slate-500">
                        {doc.fileName} · {formatFileSize(doc.fileSizeBytes)}
                        {doc.notes ? ` · ${doc.notes}` : ''}
                      </div>
                    </td>
                    <td className="px-5 py-3.5">
                      <Badge tone={docTone(doc.status)}>{humanizeLabel(doc.status)}</Badge>
                    </td>
                    <td className="px-5 py-3.5 text-right">
                      <div className="inline-flex flex-wrap justify-end gap-2">
                        <Button
                          variant="outline"
                          size="sm"
                          onClick={() => documentApi.downloadBlob(doc.id, doc.fileName)}
                        >
                          <Download className="h-3.5 w-3.5" />
                          Download
                        </Button>
                        {isHr && doc.status !== 'VERIFIED' && (
                          <Button
                            size="sm"
                            onClick={() =>
                              reviewMutation.mutate({ id: doc.id, status: 'VERIFIED', version: doc.version })
                            }
                          >
                            <CheckCircle2 className="h-3.5 w-3.5" />
                            Verify
                          </Button>
                        )}
                        {isHr && doc.status !== 'OVERRIDDEN' && (
                          <>
                            <Button
                              variant="outline"
                              size="sm"
                              onClick={() => requestOverrideApprovalMutation.mutate(doc.id)}
                            >
                              Request Override
                            </Button>
                            <Button
                              variant="secondary"
                              size="sm"
                              onClick={() => applyOverrideMutation.mutate({ id: doc.id, version: doc.version })}
                            >
                              <ShieldAlert className="h-3.5 w-3.5" />
                              Apply Override
                            </Button>
                          </>
                        )}
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </Card>

      <Modal
        open={uploadOpen}
        onClose={() => setUploadOpen(false)}
        title="Upload Employee Document"
        description="Accepted formats: PDF, PNG, JPEG, DOCX (max 10 MB)."
      >
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (file) uploadMutation.mutate();
          }}
          className="space-y-4"
        >
          <div>
            <label htmlFor="doc-emp" className="mb-1 block text-xs font-medium text-slate-700">
              Employee *
            </label>
            <Select id="doc-emp" required value={employeeId} onChange={(e) => setEmployeeId(e.target.value)}>
              <option value="">Select employee</option>
              {employees.map((e) => (
                <option key={e.id} value={e.id}>
                  {e.fullName} ({e.employeeCode})
                </option>
              ))}
            </Select>
          </div>
          <div>
            <label htmlFor="doc-type" className="mb-1 block text-xs font-medium text-slate-700">
              Document Type *
            </label>
            <Select
              id="doc-type"
              value={documentType}
              onChange={(e) => setDocumentType(e.target.value as DocumentType)}
            >
              <option value="GOVERNMENT_ID">Government ID</option>
              <option value="TAX_FORM">Tax Form</option>
              <option value="OFFER_LETTER">Offer Letter</option>
              <option value="EDUCATION_CERTIFICATE">Education Certificate</option>
              <option value="BANK_DETAILS">Bank Details</option>
              <option value="RELIEVING_LETTER">Relieving Letter</option>
              <option value="OTHER">Other</option>
            </Select>
          </div>
          <div>
            <label htmlFor="doc-file" className="mb-1 block text-xs font-medium text-slate-700">
              File *
            </label>
            <Input
              id="doc-file"
              type="file"
              required
              accept=".pdf,.png,.jpg,.jpeg,.docx"
              onChange={(e) => setFile(e.target.files?.[0] ?? null)}
            />
          </div>
          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
            <Button variant="outline" onClick={() => setUploadOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={!file || uploadMutation.isPending}>
              {uploadMutation.isPending ? 'Uploading...' : 'Upload'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
