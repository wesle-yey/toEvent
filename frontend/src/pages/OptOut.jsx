import { useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import api from '../services/api';

export default function OptOut() {
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token');
  const [status, setStatus] = useState(token ? 'loading' : 'error');
  const [message, setMessage] = useState(
    token ? '' : 'Link de opt-out inválido ou incompleto.'
  );

  useEffect(() => {
    if (!token) return;
    let active = true;

    api.post('/api/notifications/opt-out', { token })
      .then((res) => {
        if (active) {
          setStatus('success');
          setMessage(res.data?.message || 'Notificações desativadas com sucesso.');
        }
      })
      .catch((err) => {
        if (active) {
          setStatus('error');
          setMessage(err.response?.data?.message || 'O link de opt-out expirou ou é inválido.');
        }
      });

    return () => {
      active = false;
    };
  }, [token]);

  return (
    <main className="auth-page">
      <section className="auth-card" style={{ textAlign: 'center' }}>
        <header className="auth-header">
          <Link className="brand" to="/login">
            <span className="brand-mark" aria-hidden="true">t</span>
            <span>toEvent</span>
          </Link>
          <h1>Preferências de notificação</h1>
        </header>

        {status === 'loading' && <p>Atualizando suas preferências...</p>}
        {status === 'success' && (
          <div className="form-message form-message-success" role="status" style={{ marginBottom: '20px' }}>
            {message}
          </div>
        )}
        {status === 'error' && (
          <div className="form-message form-message-error" role="alert" style={{ marginBottom: '20px' }}>
            {message}
          </div>
        )}

        <Link to="/dashboard" className="button button-primary" style={{ textDecoration: 'none' }}>
          Ir para o toEvent
        </Link>
      </section>
    </main>
  );
}
