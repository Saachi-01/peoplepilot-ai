import React, { useState } from 'react';
import { Modal } from '@/components/ui/Modal';
import { Input } from '@/components/ui/Input';
import { Button } from '@/components/ui/Button';

interface DepartmentModalProps {
  open: boolean;
  onClose: () => void;
  onCreate: (input: { name: string; code: string; description?: string }) => Promise<void>;
  errorMessage: string | null;
  isSubmitting: boolean;
}

export function DepartmentModal({
  open,
  onClose,
  onCreate,
  errorMessage,
  isSubmitting,
}: DepartmentModalProps) {
  const [name, setName] = useState('');
  const [code, setCode] = useState('');
  const [description, setDescription] = useState('');

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await onCreate({ name, code, description: description || undefined });
    setName('');
    setCode('');
    setDescription('');
  };

  return (
    <Modal
      open={open}
      onClose={onClose}
      title="Create Department"
      description="Add an organizational department for employee assignment."
    >
      <form onSubmit={handleSubmit} className="space-y-4">
        {errorMessage && (
          <div role="alert" className="rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-xs text-rose-700">
            {errorMessage}
          </div>
        )}

        <div>
          <label htmlFor="dept-name" className="mb-1 block text-xs font-medium text-slate-700">
            Department Name *
          </label>
          <Input
            id="dept-name"
            required
            placeholder="Finance"
            value={name}
            onChange={(e) => setName(e.target.value)}
          />
        </div>

        <div>
          <label htmlFor="dept-code" className="mb-1 block text-xs font-medium text-slate-700">
            Department Code *
          </label>
          <Input
            id="dept-code"
            required
            placeholder="FIN"
            value={code}
            onChange={(e) => setCode(e.target.value)}
          />
        </div>

        <div>
          <label htmlFor="dept-desc" className="mb-1 block text-xs font-medium text-slate-700">
            Description
          </label>
          <Input
            id="dept-desc"
            placeholder="Corporate finance & payroll operations"
            value={description}
            onChange={(e) => setDescription(e.target.value)}
          />
        </div>

        <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
          <Button variant="outline" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" disabled={isSubmitting}>
            {isSubmitting ? 'Creating...' : 'Create Department'}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
