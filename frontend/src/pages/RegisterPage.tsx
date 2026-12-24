import { FormEvent, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Zap, AlertCircle } from 'lucide-react';
import { useAuth } from '../context/AuthContext';

export function RegisterPage() {
  const { register } = useAuth();
  const navigate = useNavigate();
  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
    studentId: '',
    college: '',
    department: '',
    phone: '',
    yearOfStudy: '',
  });
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      await register(form);
      navigate('/participant', { replace: true });
    } catch (err: any) {
      setError(err.response?.data?.message || 'Registration failed. Check all fields and try again.');
    } finally {
      setSubmitting(false);
    }
  };

  const update = (key: keyof typeof form, value: string) => setForm((prev) => ({ ...prev, [key]: value }));

  return (
    <div className="min-h-screen flex items-center justify-center p-4">
      <div className="w-full max-w-lg bg-navy-900/90 border border-navy-700 rounded-2xl shadow-2xl p-8 backdrop-blur">
        <div className="flex flex-col items-center text-center mb-6">
          <div className="w-12 h-12 rounded-2xl bg-gradient-to-br from-red-500 to-rose-700 flex items-center justify-center shadow-lg shadow-red-600/30 mb-3">
            <Zap className="w-7 h-7 text-white" />
          </div>
          <h1 className="text-2xl font-extrabold text-white">Participant Registration</h1>
          <p className="text-xs text-slate-400 mt-1">Instant access — join competitions and use your buzzer immediately</p>
        </div>

        {error && (
          <div className="flex items-center gap-2 p-3 mb-4 rounded-xl bg-rose-500/15 border border-rose-500/30 text-rose-300 text-sm">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field label="Full Name *" value={form.fullName} onChange={(v) => update('fullName', v)} placeholder="Aarav Sharma" required />
            <Field label="Student ID *" value={form.studentId} onChange={(v) => update('studentId', v)} placeholder="CS2026-042" required />
          </div>
          <Field label="Email *" type="email" value={form.email} onChange={(v) => update('email', v)} placeholder="student@college.edu" required />
          <Field label="College *" value={form.college} onChange={(v) => update('college', v)} placeholder="e.g. ABC Institute of Technology" required />
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field label="Department *" value={form.department} onChange={(v) => update('department', v)} placeholder="Computer Science" required />
            <Field label="Year of Study" value={form.yearOfStudy} onChange={(v) => update('yearOfStudy', v)} placeholder="3rd Year" />
          </div>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <Field label="Phone" value={form.phone} onChange={(v) => update('phone', v)} placeholder="+91 9876543210" />
            <Field label="Password * (min 8)" type="password" value={form.password} onChange={(v) => update('password', v)} placeholder="••••••••" required minLength={8} />
          </div>

          <button
            type="submit"
            disabled={submitting}
            className="w-full py-3 rounded-xl bg-gradient-to-r from-red-600 to-rose-600 hover:from-red-500 hover:to-rose-500 disabled:opacity-60 text-white font-semibold shadow-lg shadow-red-600/25 transition mt-2"
          >
            {submitting ? 'Creating Account...' : 'Create Participant Account'}
          </button>
        </form>

        <p className="text-center text-sm text-slate-400 mt-6">
          Already registered?{' '}
          <Link to="/login" className="text-red-400 hover:text-red-300 font-semibold">
            Sign in
          </Link>
        </p>
      </div>
    </div>
  );
}

function Field({
  label,
  value,
  onChange,
  placeholder,
  type = 'text',
  required,
  minLength,
}: {
  label: string;
  value: string;
  onChange: (val: string) => void;
  placeholder?: string;
  type?: string;
  required?: boolean;
  minLength?: number;
}) {
  return (
    <div>
      <label className="block text-[11px] font-semibold text-slate-300 mb-1 uppercase tracking-wider">{label}</label>
      <input
        type={type}
        required={required}
        minLength={minLength}
        value={value}
        onChange={(e) => onChange(e.target.value)}
        placeholder={placeholder}
        className="w-full px-3.5 py-2.5 rounded-xl bg-navy-950 border border-navy-700 text-white text-sm placeholder:text-slate-500 focus:outline-none focus:ring-2 focus:ring-red-500/50 focus:border-red-500"
      />
    </div>
  );
}
