import { useState } from 'react';
import { Link, NavLink, useLocation, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';

export function Navbar() {
  const { isAuthenticated, user, isUser, isOrganizer, logout } = useAuth();
  const [menuOpen, setMenuOpen] = useState(false);
  const location = useLocation();
  const navigate = useNavigate();

  const scrollToSection = (id) => {
    setMenuOpen(false);
    if (location.pathname !== '/') {
      navigate('/', { state: { scrollTo: id } });
      return;
    }
    document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  const handleLogout = () => {
    setMenuOpen(false);
    logout();
    navigate('/login');
  };

  return (
    <header className="navbar">
      <div className="container navbar__inner">
        <Link to="/" className="navbar__brand" onClick={() => setMenuOpen(false)}>
          <span className="navbar__logo" aria-hidden="true">
            EF
          </span>
          <span className="navbar__title">
            <strong>EventFlow</strong>
            <small>FSD-07</small>
          </span>
        </Link>

        <button
          type="button"
          className="navbar__toggle"
          aria-expanded={menuOpen}
          aria-label="Toggle navigation menu"
          onClick={() => setMenuOpen((prev) => !prev)}
        >
          {menuOpen ? '✕' : '☰'}
        </button>

        <nav className={`navbar__nav ${menuOpen ? 'navbar__nav--open' : ''}`} aria-label="Primary">
          <button
            type="button"
            className="navbar__link navbar__link--btn"
            onClick={() => scrollToSection('live-events')}
          >
            Events
          </button>
          <button
            type="button"
            className="navbar__link navbar__link--btn"
            onClick={() => scrollToSection('how-it-works')}
          >
            Flow
          </button>

          {isUser && (
            <NavLink
              to="/dashboard"
              className={({ isActive }) => `navbar__link ${isActive ? 'navbar__link--active' : ''}`}
              onClick={() => setMenuOpen(false)}
            >
              My Registrations
            </NavLink>
          )}

          {isOrganizer && (
            <NavLink
              to="/organizer"
              className={({ isActive }) => `navbar__link ${isActive ? 'navbar__link--active' : ''}`}
              onClick={() => setMenuOpen(false)}
            >
              Organizer Studio
            </NavLink>
          )}

          <div className="navbar__actions">
            {isAuthenticated ? (
              <>
                <span className="user-pill">
                  <span className={`role-dot role-dot--${user.role.toLowerCase()}`} />
                  <span className="user-pill__name">{user.name}</span>
                  <span className="user-pill__role">{user.role}</span>
                </span>
                <button type="button" className="btn btn--ghost btn--sm" onClick={handleLogout}>
                  Sign Out
                </button>
              </>
            ) : (
              <>
                <Link
                  to="/login"
                  className="btn btn--ghost btn--sm"
                  onClick={() => setMenuOpen(false)}
                >
                  Sign In
                </Link>
                <Link
                  to="/register"
                  className="btn btn--primary btn--sm"
                  onClick={() => setMenuOpen(false)}
                >
                  Create Account
                </Link>
              </>
            )}
          </div>
        </nav>
      </div>
    </header>
  );
}
