import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import api from '../services/api';
import {
  getBrowserPermission,
  isPushSupported,
  optOutPushNotifications,
  subscribeBrowserPush,
} from '../services/pushNotifications';

const TIMEZONES = [
  'America/Sao_Paulo',
  'America/Manaus',
  'America/Belem',
  'America/Fortaleza',
  'America/Recife',
  'America/Cuiaba',
  'America/Rio_Branco',
  'Europe/Lisbon',
  'UTC',
];

export default function Settings() {
  const navigate = useNavigate();

  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [timezone, setTimezone] = useState('America/Sao_Paulo');
  const [isPremium, setIsPremium] = useState(false);
  const [pushNotificationsEnabled, setPushNotificationsEnabled] = useState(false);
  const [emailNotificationsEnabled, setEmailNotificationsEnabled] = useState(false);
  const [defaultReminderDaysBefore, setDefaultReminderDaysBefore] = useState(0);
  const [activeSubscriptionsCount, setActiveSubscriptionsCount] = useState(0);
  const [vapidConfigured, setVapidConfigured] = useState(false);

  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');

  const [loading, setLoading] = useState(true);
  const [savingPrefs, setSavingPrefs] = useState(false);
  const [savingPassword, setSavingPassword] = useState(false);
  const [testingPush, setTestingPush] = useState(false);
  const [deletingAccount, setDeletingAccount] = useState(false);
  const [message, setMessage] = useState('');
  const [error, setError] = useState('');
  const [browserPermission, setBrowserPermission] = useState(() => getBrowserPermission());

  async function loadSettings() {
    try {
      const [userRes, statusRes] = await Promise.all([
        api.get('/api/users'),
        api.get('/api/notifications/status'),
      ]);
      const u = userRes.data;
      setName(u.name || '');
      setEmail(u.email || '');
      setTimezone(u.timezone || 'America/Sao_Paulo');
      const premium = Boolean(u.premium);
      setIsPremium(premium);
      setPushNotificationsEnabled(u.pushNotificationsEnabled === true);
      setEmailNotificationsEnabled(u.emailNotificationsEnabled === true);
      setDefaultReminderDaysBefore(premium ? (u.defaultReminderDaysBefore ?? 1) : 0);
      setActiveSubscriptionsCount(statusRes.data?.activeSubscriptionsCount ?? 0);
      setVapidConfigured(Boolean(statusRes.data?.vapidConfigured));
      setBrowserPermission(getBrowserPermission());
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível carregar suas configurações.');
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    let active = true;
    Promise.all([
      api.get('/api/users'),
      api.get('/api/notifications/status'),
    ])
      .then(([userRes, statusRes]) => {
        if (!active) return;
        const u = userRes.data;
        setName(u.name || '');
        setEmail(u.email || '');
        setTimezone(u.timezone || 'America/Sao_Paulo');
        const premium = Boolean(u.premium);
        setIsPremium(premium);
        setPushNotificationsEnabled(u.pushNotificationsEnabled === true);
        setEmailNotificationsEnabled(u.emailNotificationsEnabled === true);
        setDefaultReminderDaysBefore(premium ? (u.defaultReminderDaysBefore ?? 1) : 0);
        setActiveSubscriptionsCount(statusRes.data?.activeSubscriptionsCount ?? 0);
        setVapidConfigured(Boolean(statusRes.data?.vapidConfigured));
        setBrowserPermission(getBrowserPermission());
      })
      .catch((err) => {
        if (active) {
          setError(err.response?.data?.message || 'Não foi possível carregar suas configurações.');
        }
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  async function handleSavePreferences(event) {
    event.preventDefault();
    setSavingPrefs(true);
    setError('');
    setMessage('');

    try {
      await api.put('/api/users/preferences', {
        name,
        timezone,
        pushNotificationsEnabled,
        emailNotificationsEnabled,
        defaultReminderDaysBefore: isPremium ? Number(defaultReminderDaysBefore) : 0,
      });
      if (!pushNotificationsEnabled) {
        await optOutPushNotifications();
      }
      await loadSettings();
      if (!pushNotificationsEnabled && !emailNotificationsEnabled) {
        setMessage('Preferências salvas. As notificações estão desativadas na sua conta.');
      } else if (pushNotificationsEnabled && activeSubscriptionsCount === 0) {
        setMessage('Preferências salvas! Clique em "Conectar este navegador" para receber push aqui.');
      } else {
        setMessage('Preferências salvas com sucesso!');
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível salvar as preferências.');
    } finally {
      setSavingPrefs(false);
    }
  }

  async function handleEnablePushNow() {
    setError('');
    setMessage('');
    try {
      const result = await subscribeBrowserPush();
      setBrowserPermission(getBrowserPermission());
      if (result.subscribed) {
        setPushNotificationsEnabled(true);
        await loadSettings();
        setMessage('Notificações push ativadas neste navegador!');
      } else if (result.reason === 'denied') {
        setError('Permissão bloqueada pelo navegador. Libere notificações nas configurações do site.');
      } else if (result.reason === 'vapid_unconfigured') {
        setError('As chaves VAPID ainda não foram configuradas no servidor.');
      } else {
        setError('Seu navegador não suporta notificações Web Push.');
      }
    } catch (err) {
      setError(err.response?.data?.message || 'Erro ao ativar notificações push.');
    }
  }

  async function handleOptOutPush() {
    setError('');
    setMessage('');
    try {
      await optOutPushNotifications();
      setPushNotificationsEnabled(false);
      await loadSettings();
      setMessage('Notificações push desativadas na sua conta.');
    } catch (err) {
      setError(err.response?.data?.message || 'Erro ao desativar notificações push.');
    }
  }

  async function handleSendTestPush() {
    setTestingPush(true);
    setError('');
    setMessage('');
    try {
      const { data } = await api.post('/api/notifications/test');
      setMessage(data.message || 'Teste disparado.');
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível enviar a notificação de teste.');
    } finally {
      setTestingPush(false);
    }
  }

  async function handleChangePassword(event) {
    event.preventDefault();
    setSavingPassword(true);
    setError('');
    setMessage('');
    try {
      const { data } = await api.put('/api/users/password', {
        currentPassword,
        newPassword,
      });
      setCurrentPassword('');
      setNewPassword('');
      setMessage(data.message || 'Senha alterada com sucesso.');
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível alterar a senha.');
    } finally {
      setSavingPassword(false);
    }
  }

  async function handleDeleteAccount() {
    const confirmed = window.confirm(
      'Tem certeza que deseja excluir sua conta? Todos os seus eventos e dados serão removidos permanentemente.'
    );
    if (!confirmed) return;

    setDeletingAccount(true);
    setError('');
    try {
      await api.delete('/api/users');
      navigate('/login', { replace: true });
    } catch (err) {
      setError(err.response?.data?.message || 'Não foi possível excluir sua conta.');
      setDeletingAccount(false);
    }
  }

  return (
    <main className="dashboard-page">
      <header className="dashboard-header">
        <Link className="brand" to="/dashboard" aria-label="toEvent - voltar ao dashboard">
          <span className="brand-mark" aria-hidden="true">t</span>
          <span>toEvent</span>
        </Link>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px' }}>
          <Link to="/premium" className="button button-quiet" style={{ textDecoration: 'none', color: '#264832' }}>
            ⭐ Premium
          </Link>
          <Link to="/dashboard" className="button button-quiet" style={{ textDecoration: 'none' }}>
            Voltar
          </Link>
        </div>
      </header>

      <section className="events-content">
        <div className="section-heading">
          <div>
            <p className="eyebrow">Conta e privacidade</p>
            <h1>Configurações</h1>
          </div>
        </div>

        {message && (
          <div className="form-message form-message-success" style={{ marginBottom: '18px' }} role="status">
            {message}
          </div>
        )}
        {error && (
          <div className="form-message form-message-error" style={{ marginBottom: '18px' }} role="alert">
            {error}
          </div>
        )}

        {loading ? (
          <div className="status-card" role="status">
            <span className="loading-indicator" aria-hidden="true" />
            <p>Carregando configurações...</p>
          </div>
        ) : (
          <div style={{ display: 'grid', gap: '24px' }}>
            <form className="event-form-card" style={{ marginBottom: 0 }} onSubmit={handleSavePreferences}>
              <p className="eyebrow">Notificações (Opt-in) e Perfil</p>
              <h2 style={{ margin: '0 0 6px', fontSize: '20px', color: '#26352a' }}>
                Preferências de lembretes
              </h2>
              <p style={{ margin: '0 0 12px', color: '#6b756c', fontSize: '13px', lineHeight: 1.5 }}>
                As notificações ficam desativadas por padrão (opt-in). Ative abaixo os canais que deseja usar para receber lembretes — você pode desativar a qualquer momento ou silenciar eventos individuais.
              </p>

              <label className="field">
                <span>Seu nome</span>
                <input
                  type="text"
                  value={name}
                  onChange={(e) => setName(e.target.value)}
                  minLength={2}
                  maxLength={80}
                  required
                />
              </label>

              <label className="field">
                <span>E-mail da conta</span>
                <input type="email" value={email} disabled />
              </label>

              <div className="settings-grid-two">
                <label className="field">
                  <span>Fuso horário</span>
                  <select className="field-select" value={timezone} onChange={(e) => setTimezone(e.target.value)}>
                    {TIMEZONES.map((tz) => (
                      <option key={tz} value={tz}>{tz}</option>
                    ))}
                  </select>
                </label>

                <label className="field">
                  <span>Antecedência padrão dos lembretes</span>
                  <select
                    className="field-select"
                    value={isPremium ? defaultReminderDaysBefore : 0}
                    onChange={(e) => setDefaultReminderDaysBefore(Number(e.target.value))}
                    disabled={!isPremium}
                  >
                    {isPremium ? (
                      <>
                        <option value={0}>No dia do evento</option>
                        <option value={1}>1 dia antes</option>
                        <option value={3}>3 dias antes</option>
                        <option value={7}>7 dias antes</option>
                      </>
                    ) : (
                      <option value={0}>No dia do evento (plano gratuito)</option>
                    )}
                  </select>
                  {!isPremium && (
                    <small className="field-hint">
                      Lembretes antecipados estão disponíveis no{' '}
                      <Link to="/premium" style={{ color: '#264832' }}>plano Premium</Link>.
                    </small>
                  )}
                </label>
              </div>

              <label className="toggle-row">
                <input
                  type="checkbox"
                  checked={pushNotificationsEnabled}
                  onChange={(e) => setPushNotificationsEnabled(e.target.checked)}
                />
                <div>
                  <strong>Notificações Push no navegador</strong>
                  <small>
                    Permissão do navegador: {browserPermission} · Dispositivos inscritos: {activeSubscriptionsCount}
                    {!vapidConfigured ? ' (VAPID em modo simulação local)' : ''}
                  </small>
                </div>
              </label>

              <label className="toggle-row">
                <input
                  type="checkbox"
                  checked={emailNotificationsEnabled}
                  onChange={(e) => setEmailNotificationsEnabled(e.target.checked)}
                />
                <div>
                  <strong>Lembretes por e-mail</strong>
                  <small>Enviados caso você não tenha push ativo no navegador</small>
                </div>
              </label>

              <div className="event-form-actions" style={{ justifyContent: 'space-between', flexWrap: 'wrap' }}>
                <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
                  {isPushSupported() && (
                    <button type="button" className="button button-quiet" onClick={handleEnablePushNow}>
                      Conectar este navegador
                    </button>
                  )}
                  <button
                    type="button"
                    className="button button-quiet"
                    onClick={handleSendTestPush}
                    disabled={testingPush}
                  >
                    {testingPush ? 'Enviando...' : 'Testar push'}
                  </button>
                  {pushNotificationsEnabled && (
                    <button type="button" className="button button-danger" onClick={handleOptOutPush}>
                      Desativar notificações push
                    </button>
                  )}
                </div>
                <button type="submit" className="button button-primary" disabled={savingPrefs}>
                  {savingPrefs ? 'Salvando...' : 'Salvar preferências'}
                </button>
              </div>
            </form>

            <form className="event-form-card" style={{ marginBottom: 0 }} onSubmit={handleChangePassword}>
              <p className="eyebrow">Segurança</p>
              <h2 style={{ margin: '0 0 8px', fontSize: '20px', color: '#26352a' }}>Alterar senha</h2>

              <div className="settings-grid-two">
                <label className="field">
                  <span>Senha atual</span>
                  <input
                    type="password"
                    autoComplete="current-password"
                    value={currentPassword}
                    onChange={(e) => setCurrentPassword(e.target.value)}
                    required
                  />
                </label>
                <label className="field">
                  <span>Nova senha</span>
                  <input
                    type="password"
                    autoComplete="new-password"
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    minLength={8}
                    required
                  />
                </label>
              </div>

              <div className="event-form-actions">
                <button type="submit" className="button button-primary" disabled={savingPassword}>
                  {savingPassword ? 'Atualizando...' : 'Atualizar senha'}
                </button>
              </div>
            </form>

            <div className="event-form-card" style={{ marginBottom: 0, borderColor: '#f1c9c4' }}>
              <p className="eyebrow" style={{ color: '#9a5a50' }}>Zona de perigo</p>
              <h2 style={{ margin: '0 0 6px', fontSize: '19px', color: '#26352a' }}>Excluir conta</h2>
              <p style={{ margin: '0 0 12px', color: '#6b756c', fontSize: '13px' }}>
                A exclusão apaga sua conta, seus eventos e inscrições de notificação de forma irreversível.
              </p>
              <div>
                <button
                  type="button"
                  className="button button-danger"
                  onClick={handleDeleteAccount}
                  disabled={deletingAccount}
                >
                  {deletingAccount ? 'Excluindo...' : 'Excluir minha conta'}
                </button>
              </div>
            </div>
          </div>
        )}
      </section>
    </main>
  );
}
