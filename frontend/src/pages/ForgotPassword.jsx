import { useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../services/api';

export default function ForgotPassword() {
  const [email, setEmail] = useState('');
  const [loading, setLoading] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');

  async function handleSubmit(event) {
    event.preventDefault();
    setLoading(true);
    setMessage('');
    setError('');
    try {
      const { data } = await api.post('/api/auth/forgot-password', { email });
      setMessage(
        data?.message ||
          'Se houver uma conta ativa para este e-mail, enviaremos um link para redefinir sua senha.'
      );
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível solicitar a redefinição agora.');
    } finally {
      setLoading(false);
    }
  }

  return (
    <main className="auth-page">
      <section className="auth-card">
        <header className="auth-header">
          <Link className="brand" to="/login">
            <span className="brand-mark" aria-hidden="true">t</span>
            <span>toEvent</span>
          </Link>
          <h1>Recuperar senha</h1>
          <p>Enviaremos um link de redefinição para o seu e-mail cadastrado.</p>
        </header>

        <form className="auth-form" onSubmit={handleSubmit}>
          <label className="field">
            <span>E-mail</span>
            <input
              type="email"
              autoComplete="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="voce@exemplo.com"
              required
            />
          </label>

          {message && <div className="form-message form-message-success" role="status">{message}</div>}
          {error && <div className="form-message form-message-error" role="alert">{error}</div>}

          <button className="button button-primary auth-submit" type="submit" disabled={loading}>
            {loading ? 'Enviando...' : 'Enviar link de recuperação'}
          </button>
        </form>

        <p className="auth-switch">
          <Link to="/login" className="text-button" style={{ textDecoration: 'none' }}>
            ← Voltar para o login
          </Link>
        </p>
      </section>
    </main>
  );
}
