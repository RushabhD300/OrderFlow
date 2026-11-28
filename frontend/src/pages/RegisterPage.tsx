import { useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { useMutation } from '@tanstack/react-query'
import { authApi } from '../api/endpoints'
import type { RegisterInput } from '../api/types'
import { Button, Card, ErrorMessage, Field, Input } from '../components/ui'
import { fieldError, hasFieldErrors } from '../lib/errors'

export function RegisterPage() {
  const navigate = useNavigate()
  const [form, setForm] = useState<RegisterInput>({ username: '', email: '', password: '', confirmPassword: '' })
  const register = useMutation({
    mutationFn: authApi.register,
    onSuccess: () => navigate('/login?registered', { replace: true }),
  })

  const set = (key: keyof RegisterInput) => (e: React.ChangeEvent<HTMLInputElement>) =>
    setForm((f) => ({ ...f, [key]: e.target.value }))

  const mismatch = form.confirmPassword !== '' && form.password !== form.confirmPassword

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault()
    if (!mismatch) register.mutate(form)
  }

  return (
    <div className="mx-auto max-w-sm">
      <h1 className="mb-6 text-center text-2xl font-semibold tracking-tight">Create your account</h1>
      <Card>
        <form onSubmit={handleSubmit} className="space-y-4">
          {register.error && !hasFieldErrors(register.error) && <ErrorMessage error={register.error} />}
          <Field label="Username" error={fieldError(register.error, 'username')}>
            <Input value={form.username} onChange={set('username')} autoComplete="username" minLength={3} maxLength={50} required />
          </Field>
          <Field label="Email" error={fieldError(register.error, 'email')}>
            <Input type="email" value={form.email} onChange={set('email')} autoComplete="email" required />
          </Field>
          <Field label="Password" error={fieldError(register.error, 'password')}>
            <Input
              type="password"
              value={form.password}
              onChange={set('password')}
              autoComplete="new-password"
              minLength={8}
              maxLength={72}
              required
            />
          </Field>
          <Field label="Confirm password" error={mismatch ? 'Passwords do not match' : fieldError(register.error, 'confirmPassword')}>
            <Input type="password" value={form.confirmPassword} onChange={set('confirmPassword')} autoComplete="new-password" required />
          </Field>
          <Button type="submit" className="w-full" disabled={register.isPending || mismatch}>
            {register.isPending ? 'Creating account…' : 'Create account'}
          </Button>
        </form>
      </Card>
      <p className="mt-4 text-center text-sm text-stone-600">
        Already have an account?{' '}
        <Link to="/login" className="font-medium text-indigo-600 hover:underline">
          Log in
        </Link>
      </p>
    </div>
  )
}
