import React, { useEffect, useState } from 'react';
import { Modal } from '@/components/ui/Modal';
import { Input, Select } from '@/components/ui/Input';
import { Button } from '@/components/ui/Button';
import type {
  CreateEmployeeInput,
  Department,
  Employee,
  EmployeeLifecycleStatus,
  EmploymentType,
  UpdateEmployeeInput,
} from '@/types/api';

interface EmployeeFormModalProps {
  open: boolean;
  onClose: () => void;
  departments: Department[];
  managers: Employee[];
  editingEmployee: Employee | null;
  onCreate: (input: CreateEmployeeInput) => Promise<void>;
  onUpdate: (id: string, input: UpdateEmployeeInput) => Promise<void>;
  errorMessage: string | null;
  isSubmitting: boolean;
}

const EMPLOYMENT_TYPES: EmploymentType[] = ['FULL_TIME', 'PART_TIME', 'CONTRACT', 'INTERN'];
const LIFECYCLE_STATUSES: EmployeeLifecycleStatus[] = [
  'PRE_ONBOARDING',
  'ONBOARDING',
  'ACTIVE',
  'OFFBOARDING',
  'EXITED',
  'CANCELLED',
];

export function EmployeeFormModal({
  open,
  onClose,
  departments,
  managers,
  editingEmployee,
  onCreate,
  onUpdate,
  errorMessage,
  isSubmitting,
}: EmployeeFormModalProps) {
  const [employeeCode, setEmployeeCode] = useState('');
  const [fullName, setFullName] = useState('');
  const [email, setEmail] = useState('');
  const [phone, setPhone] = useState('');
  const [departmentId, setDepartmentId] = useState('');
  const [designation, setDesignation] = useState('');
  const [reportingManagerId, setReportingManagerId] = useState('');
  const [joiningDate, setJoiningDate] = useState('');
  const [employmentType, setEmploymentType] = useState<EmploymentType>('FULL_TIME');
  const [location, setLocation] = useState('');
  const [lifecycleStatus, setLifecycleStatus] = useState<EmployeeLifecycleStatus>('PRE_ONBOARDING');

  useEffect(() => {
    if (!open) return;
    if (editingEmployee) {
      setEmployeeCode(editingEmployee.employeeCode);
      setFullName(editingEmployee.fullName);
      setEmail(editingEmployee.email);
      setPhone(editingEmployee.phone ?? '');
      setDepartmentId(editingEmployee.departmentId ?? '');
      setDesignation(editingEmployee.designation);
      setReportingManagerId(editingEmployee.reportingManagerId ?? '');
      setJoiningDate(editingEmployee.joiningDate);
      setEmploymentType(editingEmployee.employmentType);
      setLocation(editingEmployee.location ?? '');
      setLifecycleStatus(editingEmployee.lifecycleStatus);
    } else {
      setEmployeeCode('');
      setFullName('');
      setEmail('');
      setPhone('');
      setDepartmentId('');
      setDesignation('');
      setReportingManagerId('');
      setJoiningDate(new Date().toISOString().slice(0, 10));
      setEmploymentType('FULL_TIME');
      setLocation('');
      setLifecycleStatus('PRE_ONBOARDING');
    }
  }, [open, editingEmployee]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (editingEmployee) {
      await onUpdate(editingEmployee.id, {
        fullName,
        email,
        phone: phone || undefined,
        departmentId: departmentId || undefined,
        designation,
        reportingManagerId: reportingManagerId || undefined,
        joiningDate,
        employmentType,
        location: location || undefined,
        lifecycleStatus,
        version: editingEmployee.version,
      });
    } else {
      await onCreate({
        employeeCode,
        fullName,
        email,
        phone: phone || undefined,
        departmentId: departmentId || undefined,
        designation,
        reportingManagerId: reportingManagerId || undefined,
        joiningDate,
        employmentType,
        location: location || undefined,
      });
    }
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title={editingEmployee ? `Edit Employee (${editingEmployee.employeeCode})` : 'Add New Employee'}
      description={
        editingEmployee
          ? 'Update employee record details within your organization.'
          : 'New employees are created with PRE_ONBOARDING status.'
      }
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        {errorMessage && (
          <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
            {errorMessage}
          </div>
        )}

        <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <label htmlFor="emp-code" className="mb-1 block text-xs font-medium text-slate-700">
              Employee ID *
            </label>
            <Input
              id="emp-code"
              required
              disabled={Boolean(editingEmployee)}
              placeholder="EMP-107"
              value={employeeCode}
              onChange={(e) => setEmployeeCode(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-name" className="mb-1 block text-xs font-medium text-slate-700">
              Full Name *
            </label>
            <Input
              id="emp-name"
              required
              placeholder="Rahul Sharma"
              value={fullName}
              onChange={(e) => setFullName(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-email" className="mb-1 block text-xs font-medium text-slate-700">
              Work Email *
            </label>
            <Input
              id="emp-email"
              type="email"
              required
              placeholder="rahul.sharma@company.com"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-phone" className="mb-1 block text-xs font-medium text-slate-700">
              Phone
            </label>
            <Input
              id="emp-phone"
              type="tel"
              placeholder="+91 98765 43210"
              value={phone}
              onChange={(e) => setPhone(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-dept" className="mb-1 block text-xs font-medium text-slate-700">
              Department
            </label>
            <Select id="emp-dept" value={departmentId} onChange={(e) => setDepartmentId(e.target.value)}>
              <option value="">Select department</option>
              {departments.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.name} ({d.code})
                </option>
              ))}
            </Select>
          </div>

          <div>
            <label htmlFor="emp-designation" className="mb-1 block text-xs font-medium text-slate-700">
              Designation *
            </label>
            <Input
              id="emp-designation"
              required
              placeholder="Backend Developer"
              value={designation}
              onChange={(e) => setDesignation(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-manager" className="mb-1 block text-xs font-medium text-slate-700">
              Reporting Manager
            </label>
            <Select
              id="emp-manager"
              value={reportingManagerId}
              onChange={(e) => setReportingManagerId(e.target.value)}
            >
              <option value="">None</option>
              {managers
                .filter((m) => m.id !== editingEmployee?.id)
                .map((m) => (
                  <option key={m.id} value={m.id}>
                    {m.fullName} ({m.employeeCode})
                  </option>
                ))}
            </Select>
          </div>

          <div>
            <label htmlFor="emp-joining" className="mb-1 block text-xs font-medium text-slate-700">
              Joining Date *
            </label>
            <Input
              id="emp-joining"
              type="date"
              required
              value={joiningDate}
              onChange={(e) => setJoiningDate(e.target.value)}
            />
          </div>

          <div>
            <label htmlFor="emp-type" className="mb-1 block text-xs font-medium text-slate-700">
              Employment Type *
            </label>
            <Select
              id="emp-type"
              value={employmentType}
              onChange={(e) => setEmploymentType(e.target.value as EmploymentType)}
            >
              {EMPLOYMENT_TYPES.map((t) => (
                <option key={t} value={t}>
                  {t.replace('_', ' ')}
                </option>
              ))}
            </Select>
          </div>

          <div>
            <label htmlFor="emp-location" className="mb-1 block text-xs font-medium text-slate-700">
              Location
            </label>
            <Input
              id="emp-location"
              placeholder="Bengaluru"
              value={location}
              onChange={(e) => setLocation(e.target.value)}
            />
          </div>

          {editingEmployee && (
            <div className="sm:col-span-2">
              <label htmlFor="emp-status" className="mb-1 block text-xs font-medium text-slate-700">
                Lifecycle Status
              </label>
              <Select
                id="emp-status"
                value={lifecycleStatus}
                onChange={(e) => setLifecycleStatus(e.target.value as EmployeeLifecycleStatus)}
              >
                {LIFECYCLE_STATUSES.map((s) => (
                  <option key={s} value={s}>
                    {s}
                  </option>
                ))}
              </Select>
            </div>
          )}
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Saving...' : editingEmployee ? 'Save Changes' : 'Create Employee'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
