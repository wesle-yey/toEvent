import { useEffect, useMemo, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import api from '../services/api';
import {
  getBrowserPermission,
  isPushSupported,
  subscribeBrowserPush,
} from '../services/pushNotifications';

function formatEventDate(value) {
  if (!value) return 'Data não informada';

  const date = new Date(`${value}T00:00:00`);
  if (Number.isNaN(date.getTime())) return value;

  return new Intl.DateTimeFormat('pt-BR', {
    day: '2-digit',
    month: 'long',
    year: 'numeric',
  }).format(date);
}

const FREE_EVENT_LIMIT = 5;

export default function Dashboard() {
  const [user, setUser] = useState(null);
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadAttempt, setLoadAttempt] = useState(0);
  const [error, setError] = useState('');

  const [showEventForm, setShowEventForm] = useState(false);
  const [editingEventId, setEditingEventId] = useState(null);
  const [eventName, setEventName] = useState('');
  const [eventDate, setEventDate] = useState('');
  const [eventTime, setEventTime] = useState('');
  const [description, setDescription] = useState('');
  const [notifyEnabled, setNotifyEnabled] = useState(true);
  const [reminderDaysBefore, setReminderDaysBefore] = useState('');
  const [saving, setSaving] = useState(false);
  const [deletingEventId, setDeletingEventId] = useState('');

  const [searchQuery, setSearchQuery] = useState('');
  const [dateFilter, setDateFilter] = useState('all'); // 'all' | 'upcoming' | 'past'
  const [todayIso] = useState(() => new Date().toISOString().slice(0, 10));

  const [pushBannerDismissed, setPushBannerDismissed] = useState(false);
  const [browserPermission, setBrowserPermission] = useState(() => getBrowserPermission());
  const [pushFeedback, setPushFeedback] = useState('');

  const navigate = useNavigate();
  const isPremium = Boolean(user?.premium);
  const isLimitReached = !isPremium && events.length >= FREE_EVENT_LIMIT;

  useEffect(() => {
    let active = true;

    async function fetchData() {
      try {
        const [eventsRes, userRes] = await Promise.all([
          api.get('/api/events'),
          api.get('/api/users'),
        ]);
        if (!Array.isArray(eventsRes.data)) {
          throw new Error('A resposta da API de eventos está em um formato inválido.');
        }
        if (active) {
          setEvents(eventsRes.data);
          setUser(userRes.data);
          setError('');
        }
      } catch (requestError) {
        if (active) {
          setError(
            requestError.response?.data?.message ||
              'Não foi possível carregar seus eventos. Tente novamente.',
          );
        }
      } finally {
        if (active) setLoading(false);
      }
    }

    fetchData();
    return () => {
      active = false;
    };
  }, [loadAttempt]);

  const filteredEvents = useMemo(() => {
    const query = searchQuery.trim().toLowerCase();

    return [...events]
      .filter((item) => {
        if (dateFilter === 'upcoming' && item.eventDate && item.eventDate < todayIso) {
          return false;
        }
        if (dateFilter === 'past' && (!item.eventDate || item.eventDate >= todayIso)) {
          return false;
        }
        if (query) {
          const matchesName = (item.eventName || '').toLowerCase().includes(query);
          const matchesDesc = (item.description || '').toLowerCase().includes(query);
          return matchesName || matchesDesc;
        }
        return true;
      })
      .sort((a, b) => (a.eventDate || '').localeCompare(b.eventDate || ''));
  }, [events, searchQuery, dateFilter, todayIso]);

  function handleOpenCreateForm() {
    setEditingEventId(null);
    setEventName('');
    setEventDate('');
    setEventTime('');
    setDescription('');
    setNotifyEnabled(true);
    setReminderDaysBefore('');
    setError('');
    setShowEventForm(true);
  }

  function handleStartEdit(item) {
    setEditingEventId(item.id);
    setEventName(item.eventName || '');
    setEventDate(item.eventDate || '');
    setEventTime(item.eventTime ? item.eventTime.slice(0, 5) : '');
    setDescription(item.description || '');
    setNotifyEnabled(item.notifyEnabled !== false);
    setReminderDaysBefore(
      isPremium && item.reminderDaysBefore !== null && item.reminderDaysBefore !== undefined
        ? String(item.reminderDaysBefore)
        : '',
    );
    setError('');
    setShowEventForm(true);
    window.scrollTo({ top: 0, behavior: 'smooth' });
  }

  function handleCloseForm() {
    setShowEventForm(false);
    setEditingEventId(null);
    setEventName('');
    setEventDate('');
    setEventTime('');
    setDescription('');
    setNotifyEnabled(true);
    setReminderDaysBefore('');
  }

  async function handleSaveEvent(event) {
    event.preventDefault();
    setError('');
    setSaving(true);

    const payload = {
      eventName,
      description,
      eventDate,
      eventTime: eventTime || null,
      notifyEnabled,
      reminderDaysBefore: reminderDaysBefore === '' ? null : Number(reminderDaysBefore),
    };

    try {
      if (editingEventId) {
        const response = await api.put(`/api/events/${encodeURIComponent(editingEventId)}`, payload);
        setEvents((currentEvents) =>
          currentEvents.map((item) => (item.id === editingEventId ? response.data : item)),
        );
      } else {
        const response = await api.post('/api/events', payload);
        setEvents((currentEvents) => [...currentEvents, response.data]);
      }
      handleCloseForm();
    } catch (requestError) {
      const isLimitError =
        requestError.response?.status === 403 ||
        requestError.response?.data?.error === 'EVENT_LIMIT_EXCEEDED';
      setError(
        requestError.response?.data?.message ||
          (isLimitError
            ? `Limite de ${FREE_EVENT_LIMIT} eventos gratuitos atingido. Faça upgrade para o plano Premium.`
            : editingEventId
              ? 'Não foi possível atualizar o evento. Verifique os dados e tente novamente.'
              : 'Não foi possível criar o evento. Verifique os dados e tente novamente.'),
      );
    } finally {
      setSaving(false);
    }
  }

  async function handleDeleteEvent(eventId) {
    const confirmed = window.confirm('Deseja excluir este evento?');
    if (!confirmed) return;

    setError('');
    setDeletingEventId(eventId);
    try {
      await api.delete(`/api/events/${encodeURIComponent(eventId)}`);
      setEvents((currentEvents) => currentEvents.filter((item) => item.id !== eventId));
    } catch (requestError) {
      setError(
        requestError.response?.data?.message ||
          'Não foi possível excluir o evento. Tente novamente.',
      );
    } finally {
      setDeletingEventId('');
    }
  }

  async function handleActivatePush() {
    setPushFeedback('');
    try {
      const result = await subscribeBrowserPush();
      setBrowserPermission(getBrowserPermission());
      if (result.subscribed) {
        setUser((current) => (current ? { ...current, pushNotificationsEnabled: true } : current));
        setPushBannerDismissed(true);
        setPushFeedback('Notificações push ativadas neste navegador!');
      } else if (result.reason === 'denied') {
        setPushFeedback('Permissão recusada no navegador. Você ainda pode ativar lembretes por e-mail nas configurações.');
        setPushBannerDismissed(true);
      } else if (result.reason === 'vapid_unconfigured') {
        setPushFeedback('Push configurado em modo local. Em produção, defina as chaves VAPID.');
        setPushBannerDismissed(true);
      }
    } catch {
      setPushFeedback('Não foi possível ativar as notificações neste navegador.');
    }
  }

  function handleDismissPushBanner() {
    setPushBannerDismissed(true);
  }

  function handleLogout() {
    navigate('/logout');
  }

  const showPushOptInBanner =
    !loading &&
    !pushBannerDismissed &&
    user?.pushNotificationsEnabled !== true &&
    isPushSupported() &&
    browserPermission === 'default';

  return (
    <main className="dashboard-page">
      <header className="dashboard-header">
        <Link className="brand" to="/dashboard" aria-label="toEvent - meus eventos">
          <span className="brand-mark" aria-hidden="true">t</span>
          <span>toEvent</span>
        </Link>
        <div style={{ display: 'flex', alignItems: 'center', gap: '8px', flexWrap: 'wrap' }}>
          <Link className="button button-quiet" to="/settings" style={{ textDecoration: 'none' }}>
            Configurações
          </Link>
          <Link className="button button-quiet" to="/premium" style={{ textDecoration: 'none', color: '#264832' }}>
            ⭐ {isPremium ? 'Meu Premium' : 'Premium'}
          </Link>
          <button className="button button-quiet" type="button" onClick={handleLogout}>
            Sair
          </button>
        </div>
      </header>

      <section className="events-content" aria-labelledby="events-title">
        <div className="section-heading">
          <div>
            <p className="eyebrow">Seus momentos, organizados</p>
            <h1 id="events-title">
              Meus eventos{' '}
              <span
                className="event-count"
                style={{
                  fontSize: '13px',
                  fontWeight: 600,
                  color: isPremium ? '#166534' : isLimitReached ? '#92400e' : '#2b5238',
                  backgroundColor: isPremium ? '#dcfce7' : isLimitReached ? '#fef3c7' : '#eaf6ee',
                  border: `1px solid ${isPremium ? '#bbf7d0' : isLimitReached ? '#fde68a' : '#cce7d3'}`,
                  borderRadius: '9999px',
                  padding: '3px 10px',
                }}
              >
                {isPremium ? `⭐ Premium · ${events.length} eventos` : `${events.length}/${FREE_EVENT_LIMIT} gratuitos`}
              </span>
            </h1>
          </div>
          {!loading && events.length > 0 && (
            <button
              className="button button-primary"
              type="button"
              onClick={showEventForm && !editingEventId ? handleCloseForm : handleOpenCreateForm}
            >
              <span aria-hidden="true">+</span> Criar evento
            </button>
          )}
        </div>

        {showPushOptInBanner && (
          <div className="push-banner" role="region" aria-label="Notificações push">
            <div>
              <strong>Quer receber lembretes no navegador?</strong>
              <p>
                As notificações estão desativadas por padrão (opt-in). Ative o push neste navegador para receber
                os avisos dos seus eventos; você pode desativar quando quiser em Configurações.
              </p>
            </div>
            <div style={{ display: 'flex', gap: '8px', flexWrap: 'wrap' }}>
              <button type="button" className="button button-primary" onClick={handleActivatePush}>
                Ativar notificações
              </button>
              <button type="button" className="button button-quiet" onClick={handleDismissPushBanner}>
                Agora não
              </button>
            </div>
          </div>
        )}

        {pushFeedback && (
          <div className="form-message form-message-success" style={{ marginBottom: '18px' }} role="status">
            {pushFeedback}
          </div>
        )}

        {isLimitReached && !editingEventId && (
          <div
            className="form-message"
            style={{
              background: '#fffbeb',
              borderColor: '#fde68a',
              color: '#92400e',
              marginBottom: '24px',
              display: 'flex',
              justifyContent: 'space-between',
              alignItems: 'center',
              flexWrap: 'wrap',
              gap: '12px',
            }}
            role="status"
          >
            <div>
              <strong>Limite de {FREE_EVENT_LIMIT} eventos gratuitos atingido.</strong>
              <p style={{ margin: '4px 0 0', fontSize: '13px', color: '#b45309' }}>
                Para cadastrar novos eventos sem restrições, faça upgrade para o plano Premium.
              </p>
            </div>
            <Link
              to="/premium"
              className="button button-primary"
              style={{
                textDecoration: 'none',
                minHeight: '36px',
                padding: '0 14px',
                fontSize: '13px',
              }}
            >
              Conhecer Premium ⭐
            </Link>
          </div>
        )}

        {error && (
          <div className="form-message form-message-error dashboard-error" role="alert">
            <span>{error}</span>
            <div style={{ display: 'flex', gap: '8px', alignItems: 'center' }}>
              {(error.toLowerCase().includes('limite') || error.toLowerCase().includes('premium')) && (
                <Link
                  to="/premium"
                  className="button button-primary"
                  style={{ textDecoration: 'none', minHeight: '32px', padding: '0 12px', fontSize: '12px' }}
                >
                  Ver Premium ⭐
                </Link>
              )}
              {!loading && (
                <button
                  className="retry-button"
                  type="button"
                  onClick={() => {
                    setLoading(true);
                    setLoadAttempt((attempt) => attempt + 1);
                  }}
                >
                  Tentar novamente
                </button>
              )}
            </div>
          </div>
        )}

        {showEventForm && (
          <form className="event-form-card" onSubmit={handleSaveEvent}>
            <div className="event-form-heading">
              <div>
                <p className="eyebrow">{editingEventId ? 'Atualizar momento' : 'Um novo momento'}</p>
                <h2>{editingEventId ? 'Editar evento' : 'Criar evento'}</h2>
              </div>
              <button
                className="icon-button"
                type="button"
                onClick={handleCloseForm}
                aria-label="Fechar formulário"
              >
                ×
              </button>
            </div>
            <label className="field">
              <span>Nome do evento</span>
              <input
                autoFocus
                type="text"
                value={eventName}
                onChange={(event) => setEventName(event.target.value)}
                placeholder="Ex.: Reunião de alinhamento"
                maxLength={120}
                required
              />
            </label>
            <div className="settings-grid-two">
              <label className="field">
                <span>Data</span>
                <input
                  type="date"
                  value={eventDate}
                  onChange={(event) => setEventDate(event.target.value)}
                  required
                />
              </label>
              <label className="field">
                <span>Horário <small>(opcional)</small></span>
                <input
                  type="time"
                  value={eventTime}
                  onChange={(event) => setEventTime(event.target.value)}
                />
              </label>
            </div>
            <label className="field">
              <span>Descrição <small>(opcional)</small></span>
              <textarea
                rows="3"
                value={description}
                onChange={(event) => setDescription(event.target.value)}
                placeholder="Adicione alguns detalhes..."
                maxLength={500}
              />
            </label>
            <div className="settings-grid-two">
              <label className="toggle-row" style={{ margin: 0 }}>
                <input
                  type="checkbox"
                  checked={notifyEnabled}
                  onChange={(e) => setNotifyEnabled(e.target.checked)}
                />
                <div>
                  <strong>Enviar lembrete deste evento</strong>
                  <small>
                    Só é enviado se as notificações estiverem ativas na sua conta
                  </small>
                </div>
              </label>
              <label className="field">
                <span>Antecedência do lembrete</span>
                <select
                  className="field-select"
                  value={isPremium ? reminderDaysBefore : ''}
                  onChange={(e) => setReminderDaysBefore(e.target.value)}
                  disabled={!notifyEnabled || !isPremium}
                >
                  <option value="">
                    Usar padrão da conta ({isPremium ? (user?.defaultReminderDaysBefore ?? 1) : 0}d)
                  </option>
                  <option value="0">No dia do evento</option>
                  {isPremium && (
                    <>
                      <option value="1">1 dia antes</option>
                      <option value="3">3 dias antes</option>
                      <option value="7">7 dias antes</option>
                    </>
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
            <div className="event-form-actions">
              <button
                className="button button-quiet"
                type="button"
                onClick={handleCloseForm}
                disabled={saving}
              >
                Cancelar
              </button>
              <button
                className="button button-primary"
                type="submit"
                disabled={saving || (isLimitReached && !editingEventId)}
                title={
                  isLimitReached && !editingEventId
                    ? `Limite de ${FREE_EVENT_LIMIT} eventos atingido`
                    : ''
                }
              >
                {saving
                  ? 'Salvando...'
                  : editingEventId
                    ? 'Salvar alterações'
                    : isLimitReached
                      ? `Limite atingido (${FREE_EVENT_LIMIT}/${FREE_EVENT_LIMIT})`
                      : 'Salvar evento'}
              </button>
            </div>
          </form>
        )}

        {!loading && events.length > 0 && (
          <div className="events-toolbar">
            <input
              type="search"
              className="events-search"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              placeholder="Buscar por nome ou descrição..."
              aria-label="Buscar eventos"
            />
            <div className="filter-pills" role="group" aria-label="Filtrar eventos por data">
              <button
                type="button"
                className={`filter-pill ${dateFilter === 'all' ? 'is-active' : ''}`}
                onClick={() => setDateFilter('all')}
              >
                Todos
              </button>
              <button
                type="button"
                className={`filter-pill ${dateFilter === 'upcoming' ? 'is-active' : ''}`}
                onClick={() => setDateFilter('upcoming')}
              >
                Próximos
              </button>
              <button
                type="button"
                className={`filter-pill ${dateFilter === 'past' ? 'is-active' : ''}`}
                onClick={() => setDateFilter('past')}
              >
                Passados
              </button>
            </div>
          </div>
        )}

        {loading ? (
          <div className="status-card" role="status">
            <span className="loading-indicator" aria-hidden="true" />
            <p>Carregando seus eventos...</p>
          </div>
        ) : events.length === 0 ? (
          <div className="empty-state">
            <span className="empty-illustration" aria-hidden="true">✳</span>
            <h2>Todo grande momento começa com um plano.</h2>
            <p>Você ainda não adicionou nenhum evento. Crie o primeiro e deixe tudo organizado.</p>
            {!showEventForm && (
              <button
                className="button button-primary"
                type="button"
                onClick={handleOpenCreateForm}
              >
                Criar meu primeiro evento
              </button>
            )}
          </div>
        ) : filteredEvents.length === 0 ? (
          <div className="empty-state">
            <h2>Nenhum evento encontrado</h2>
            <p>Tente ajustar o termo de busca ou o filtro selecionado.</p>
          </div>
        ) : (
          <ul className="event-list">
            {filteredEvents.map((item) => (
              <li className="event-card" key={item.id}>
                <div className="event-date" aria-label={formatEventDate(item.eventDate)}>
                  <span>{item.eventDate?.slice(8, 10) || '--'}</span>
                  <small>
                    {item.eventDate
                      ? new Intl.DateTimeFormat('pt-BR', { month: 'short' })
                          .format(new Date(`${item.eventDate}T00:00:00`))
                          .replace('.', '')
                      : '---'}
                  </small>
                </div>
                <div className="event-details">
                  <h2>{item.eventName}</h2>
                  <p className="event-full-date">
                    {formatEventDate(item.eventDate)}
                    {item.eventTime ? ` às ${item.eventTime.slice(0, 5)}` : ''}
                    {item.notifyEnabled === false ? ' · Sem lembrete' : ''}
                  </p>
                  {item.description && <p className="event-description">{item.description}</p>}
                </div>
                <div className="event-actions">
                  <button
                    className="button button-quiet"
                    type="button"
                    onClick={() => handleStartEdit(item)}
                    disabled={saving || deletingEventId === item.id}
                  >
                    Editar
                  </button>
                  <button
                    className="button button-danger"
                    type="button"
                    onClick={() => handleDeleteEvent(item.id)}
                    disabled={deletingEventId === item.id}
                  >
                    {deletingEventId === item.id ? 'Excluindo...' : 'Excluir'}
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </section>
    </main>
  );
}
