import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';

export function RegisterPage() {
  const { register } = useAuth();
  const { notify } = useToast();
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirmPassword, setConfirmPassword] = useState('');
  const [role, setRole] = useState('USER');
  const [inviteCode, setInviteCode] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');

    if (password !== confirmPassword) {
      setError('Password and confirm password do not match.');
      return;
    }

    if (role === 'ORGANIZER' && !inviteCode.trim()) {
      setError('Organizer invite secret is required to register as an ORGANIZER.');
      return;
    }

    setSubmitting(true);
    try {
      const payload = {
        name: name.trim(),
        email: email.trim(),
        password,
        confirmPassword,
        role,
        ...(role === 'ORGANIZER' ? { inviteCode: inviteCode.trim() } : {}),
      };
      const res = await register(payload, role === 'ORGANIZER' ? inviteCode.trim() : '');
      notify(`Account created as ${res.user.role}!`, 'success');
      navigate(res.user.role === 'ORGANIZER' ? '/organizer' : '/dashboard', { replace: true });
    } catch (err) {
      setError(err.message || 'Registration failed.');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <section className="auth-section">
      <div className="auth-card auth-card--wide">
        <div className="auth-card__head">
          <span className="auth-card__eyebrow">Role-Controlled Onboarding</span>
          <h1>Create Account</h1>
          <p>Register as a USER to book events, or as an ORGANIZER with an invite secret.</p>
        </div>

        {error && (
          <div className="alert alert--error" role="alert">
            <span>{error}</span>
          </div>
        )}

        <form className="form" onSubmit={handleSubmit}>
          <div className="field">
            <label htmlFor="reg-name">Full Name</label>
            <input
              id="reg-name"
              name="name"
              type="text"
              className="input"
              autoComplete="name"
              minLength={2}
              maxLength={100}
              required
              value={name}
              onChange={(e) => setName(e.target.value)}
            />
            <div className="error-msg">Name must be at least 2 characters.</div>
          </div>

          <div className="field">
            <label htmlFor="reg-email">Email Address</label>
            <span id="reg-email-hint" className="hint">
              Format: you@example.com
            </span>
            <input
              id="reg-email"
              name="email"
              type="email"
              className="input"
              autoComplete="username"
              spellCheck={false}
              required
              aria-describedby="reg-email-hint"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
            />
            <div className="error-msg">Enter a valid email address.</div>
          </div>

          <div className="form-row">
            <div className="field">
              <label htmlFor="reg-password">Password</label>
              <span id="reg-pass-hint" className="hint">
                Minimum 8 characters
              </span>
              <div className="password-wrap">
                <input
                  id="reg-password"
                  name="new-password"
                  type={showPassword ? 'text' : 'password'}
                  className="input"
                  autoComplete="new-password"
                  minLength={8}
                  required
                  aria-describedby="reg-pass-hint"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                />
                <button
                  type="button"
                  className="password-toggle"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                >
                  {showPassword ? 'Hide' : 'Show'}
                </button>
              </div>
              <div className="error-msg">Password must be at least 8 characters.</div>
            </div>

            <div className="field">
              <label htmlFor="reg-confirm">Confirm Password</label>
              <span className="hint">Re-enter password</span>
              <input
                id="reg-confirm"
                name="confirm-password"
                type={showPassword ? 'text' : 'password'}
                className="input"
                autoComplete="new-password"
                minLength={8}
                required
                value={confirmPassword}
                onChange={(e) => setConfirmPassword(e.target.value)}
              />
              <div className="error-msg">Please confirm your password.</div>
            </div>
          </div>

          <div className="field">
            <span className="field-label">Account Role</span>
            <div className="role-switch" role="radiogroup" aria-label="Select account role">
              <button
                type="button"
                role="radio"
                aria-checked={role === 'USER'}
                className={`role-switch__btn ${role === 'USER' ? 'role-switch__btn--active' : ''}`}
                onClick={() => setRole('USER')}
              >
                <strong>USER</strong>
                <small>Browse &amp; register for events</small>
              </button>
              <button
                type="button"
                role="radio"
                aria-checked={role === 'ORGANIZER'}
                className={`role-switch__btn ${role === 'ORGANIZER' ? 'role-switch__btn--active' : ''}`}
                onClick={() => setRole('ORGANIZER')}
              >
                <strong>ORGANIZER</strong>
                <small>Create &amp; manage events</small>
              </button>
            </div>
          </div>

          {role === 'ORGANIZER' && (
            <div className="field">
              <label htmlFor="reg-invite">Organizer Invite Secret</label>
              <span id="reg-invite-hint" className="hint">
                Validated against backend X-Organizer-Secret policy
              </span>
              <input
                id="reg-invite"
                name="inviteCode"
                type="password"
                className="input"
                required
                aria-describedby="reg-invite-hint"
                value={inviteCode}
                onChange={(e) => setInviteCode(e.target.value)}
              />
              <div className="error-msg">Organizer invite secret is required.</div>
            </div>
          )}

          <button type="submit" className="btn btn--primary btn--full" disabled={submitting}>
            {submitting ? 'Creating Account...' : 'Create Account'}
          </button>
        </form>

        <p className="auth-card__footer">
          Already have an account? <Link to="/login">Sign in</Link>
        </p>
      </div>
    </section>
  );
}
