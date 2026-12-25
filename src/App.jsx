import React from 'react'
import { useEffect, useMemo, useRef, useState } from 'react'
import Hls from 'hls.js'
import mpegts from 'mpegts.js'

const SERVER = '/api'
const TABS = [{id:'live',label:'TV ao vivo',icon:'▣'},{id:'movies',label:'Filmes',icon:'▤'},{id:'series',label:'Séries',icon:'▥'}]

function apiUrl(user, pass, action, extra = {}) {
  const url = new URL(SERVER + '/player_api.php', window.location.origin)
  url.searchParams.set('username', user)
  url.searchParams.set('password', pass)
  if (action) url.searchParams.set('action', action)
  Object.entries(extra).forEach(([key,value]) => url.searchParams.set(key, value))
  return url.toString()
}
async function api(user, pass, action, extra = {}) {
  const response = await fetch(apiUrl(user, pass, action, extra))
  if (!response.ok) throw new Error('Falha ao consultar o servidor.')
  return response.json()
}
const imageOf = item => item.stream_icon || item.cover || item.movie_image || ''
const idOf = item => String(item.stream_id ?? item.series_id ?? item.id ?? '')
const titleOf = item => item.name || item.title || 'Sem título'
const decodeURIComponentSafe = value => { try { return new TextDecoder().decode(Uint8Array.from(atob(value), c => c.charCodeAt(0))) } catch { return value } }

function VideoPlayer({ source, title, onClose, inline = false, mini = false, live = false }) {
  const videoRef = useRef(null)
  const [error, setError] = useState('')
  const [expanded, setExpanded] = useState(false)
  const [playing, setPlaying] = useState(true)
  const [muted, setMuted] = useState(false)
  useEffect(() => {
    const video = videoRef.current
    if (!video) return
    let hls
    let tsPlayer
    const absoluteSource = new URL(source, window.location.href).toString()
    setError('')
    if (source.toLowerCase().endsWith('.ts') && mpegts.isSupported()) {
      tsPlayer = mpegts.createPlayer(
        { type: 'mpegts', isLive: true, url: absoluteSource },
        { enableWorker: false, enableStashBuffer: true, stashInitialSize: 384 * 1024, liveBufferLatencyChasing: false }
      )
      tsPlayer.attachMediaElement(video)
      tsPlayer.on(mpegts.Events.ERROR, (type, detail, info) => {
        console.error('DUNA TV MPEG-TS:', { type, detail, info })
        const reason = info?.msg || info?.message || info?.code || detail || type || 'erro desconhecido'
        setError('Falha na transmissão: ' + String(reason))
      })
      tsPlayer.load()
      tsPlayer.play().catch(() => {})
    } else if (Hls.isSupported()) {
      hls = new Hls({ enableWorker: true, lowLatencyMode: true, backBufferLength: 30 })
      hls.loadSource(absoluteSource)
      hls.attachMedia(video)
      hls.on(Hls.Events.ERROR, (_, data) => {
        if (data.fatal) {
          const status = data.response?.code ? ' | HTTP ' + data.response.code : ''
          const detail = data.details || data.type || 'erro desconhecido'
          console.error('DUNA TV HLS:', data)
          setError('Falha na transmissão: ' + detail + status)
        }
      })
    } else if (video.canPlayType('application/vnd.apple.mpegurl')) {
      video.src = absoluteSource
    } else {
      setError('Este navegador não oferece suporte a este formato de transmissão.')
    }
    return () => {
      if (hls) hls.destroy()
      if (tsPlayer) { tsPlayer.pause(); tsPlayer.unload(); tsPlayer.detachMediaElement(); tsPlayer.destroy() }
      video.pause()
      video.removeAttribute('src')
      video.load()
    }
  }, [source])
  async function expandPlayer() {
    const video = videoRef.current
    if (!video) return
    setExpanded(true)
    try {
      if (video.requestFullscreen) await video.requestFullscreen()
      else if (video.webkitEnterFullscreen) video.webkitEnterFullscreen()
    } catch (error) { console.warn('Tela cheia:', error) }
  }
  function togglePlayback() {
    const video = videoRef.current
    if (!video) return
    if (video.paused) video.play().then(() => setPlaying(true)).catch(() => {})
    else { video.pause(); setPlaying(false) }
  }
  function toggleMute() {
    const video = videoRef.current
    if (!video) return
    video.muted = !video.muted
    setMuted(video.muted)
  }
  useEffect(() => {
    const sync = () => setExpanded(Boolean(document.fullscreenElement))
    document.addEventListener('fullscreenchange', sync)
    return () => document.removeEventListener('fullscreenchange', sync)
  }, [])
  return <div className={(inline ? 'player-layer inline-player' : 'player-layer') + (mini && !expanded ? ' mini-player' : '')}>
    {!mini || expanded ? <div className="player-top"><strong>{title}</strong><button className="close-player" onClick={onClose}>Parar</button></div> : <button className="mini-expand" onClick={expandPlayer} aria-label="Abrir em tela cheia"><svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 3H3v5M16 3h5v5M21 16v5h-5M3 16v5h5" /></svg></button>}
    <video ref={videoRef} controls={!live && (!mini || expanded)} autoPlay playsInline onPlay={() => setPlaying(true)} onPause={() => setPlaying(false)} onDoubleClick={expandPlayer} />
    {live && <div className="live-player-controls" aria-label="Controles da TV ao vivo">
      <button type="button" onClick={togglePlayback} aria-label={playing ? 'Pausar' : 'Reproduzir'} title={playing ? 'Pausar' : 'Reproduzir'}>{playing ? <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M8 5v14M16 5v14" /></svg> : <svg viewBox="0 0 24 24" aria-hidden="true"><path d="m8 5 12 7-12 7z" /></svg>}</button>
      <span className="live-control-separator" />
      <button type="button" onClick={toggleMute} aria-label={muted ? 'Ativar som' : 'Silenciar'} title={muted ? 'Ativar som' : 'Silenciar'}>{muted ? <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M11 5 6 9H3v6h3l5 4zM16 9l5 6m0-6-5 6" /></svg> : <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M11 5 6 9H3v6h3l5 4zM15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13" /></svg>}</button>
      <span className="live-control-separator" />
      <button type="button" onClick={expandPlayer} aria-label="Tela cheia" title="Tela cheia">⛶</button>
    </div>}
    <div className="player-error">{error}</div>
  </div>
}
export default function App() {
  const [username, setUsername] = useState(() => localStorage.getItem('duna_tv_username') || '')
  const [password, setPassword] = useState(() => localStorage.getItem('duna_tv_password') || '')
  const [logged, setLogged] = useState(false)
  const [busy, setBusy] = useState(false)
  const [notice, setNotice] = useState('')
  const [tab, setTab] = useState('live')
  const [categories, setCategories] = useState([])
  const [category, setCategory] = useState('all')
  const [items, setItems] = useState([])
  const [loading, setLoading] = useState(false)
  const [selected, setSelected] = useState(null)
  const [episodes, setEpisodes] = useState([])
  const [episodesOpen, setEpisodesOpen] = useState(false)
  const [player, setPlayer] = useState(null)
  const [epg, setEpg] = useState([])
  const [epgLoading, setEpgLoading] = useState(false)

  useEffect(() => {
    const savedUser = localStorage.getItem('duna_tv_username')
    const savedPass = localStorage.getItem('duna_tv_password')
    if (!savedUser || !savedPass) return
    let cancelled = false
    setBusy(true)
    api(savedUser, savedPass, '').then(data => {
      const info = data.user_info
      if (String(info?.auth) !== '1' || String(info?.status).toLowerCase() !== 'active') throw new Error('Login salvo inválido ou expirado.')
      if (!cancelled) { setUsername(savedUser); setPassword(savedPass); setLogged(true) }
    }).catch(() => {
      localStorage.removeItem('duna_tv_username')
      localStorage.removeItem('duna_tv_password')
      if (!cancelled) setNotice('Entre novamente com seu usuário e senha.')
    }).finally(() => { if (!cancelled) setBusy(false) })
    return () => { cancelled = true }
  }, [])

  async function login(event) {
    event.preventDefault()
    if (!username.trim() || !password) { setNotice('Informe usuário e senha.'); return }
    setBusy(true); setNotice('')
    try {
      const data = await api(username.trim(), password, '')
      const info = data.user_info
      if (String(info?.auth) !== '1' || String(info?.status).toLowerCase() !== 'active') throw new Error('Usuário ou senha inválidos/inativos.')
      localStorage.setItem('duna_tv_username', username.trim())
      localStorage.setItem('duna_tv_password', password)
      setUsername(username.trim())
      setLogged(true)
    } catch (error) { setNotice(error.message || 'Não foi possível conectar. Verifique sua internet.') }
    finally { setBusy(false) }
  }

  useEffect(() => {
    if (!logged || tab === 'home') return
    let cancelled = false
    const load = async () => {
      setLoading(true); setNotice('')
      const config = { live: ['get_live_categories','get_live_streams'], movies: ['get_vod_categories','get_vod_streams'], series: ['get_series_categories','get_series'] }[tab]
      try {
        const [cats, list] = await Promise.all([
          api(username.trim(), password, config[0]),
          api(username.trim(), password, config[1], category === 'all' ? {} : {category_id:category})
        ])
        if (!cancelled) { setCategories(Array.isArray(cats) ? cats : []); setItems(Array.isArray(list) ? list : []) }
      } catch (error) { if (!cancelled) setNotice(error.message || 'Erro ao carregar catálogo.') }
      finally { if (!cancelled) setLoading(false) }
    }
    load()
    return () => { cancelled = true }
  }, [logged, tab, category, username, password])

  const categoryName = useMemo(() => categories.find(c => String(c.category_id) === category)?.category_name || 'Todos', [categories, category])

  useEffect(() => {
    if (tab !== 'live' || !player) { setEpg([]); return }
    const channelId = player.channelId
    if (!channelId) { setEpg([]); return }
    let cancelled = false
    setEpgLoading(true)
    api(username.trim(), password, 'get_short_epg', {stream_id:channelId, limit:4})
      .then(data => { if (!cancelled) setEpg(Array.isArray(data?.epg_listings) ? data.epg_listings : []) })
      .catch(() => { if (!cancelled) setEpg([]) })
      .finally(() => { if (!cancelled) setEpgLoading(false) })
    return () => { cancelled = true }
  }, [tab, player?.channelId, username, password])
  const categoryWidth = Math.min(210, Math.max(112, (Math.max(8, ...categories.map(c => (c.category_name || '').length)) * 6.5) + 34))

  async function openItem(item) {
    if (tab === 'series') {
      setSelected(item); setEpisodes([]); setEpisodesOpen(false); setNotice('')
      try {
        const data = await api(username.trim(), password, 'get_series_info', {series_id:idOf(item)})
        const all = Object.values(data.episodes || {}).flat().sort((a,b) => Number(a.episode_num || 0) - Number(b.episode_num || 0))
        setEpisodes(all)
        if (!all.length) setNotice('Não foram encontrados episódios para esta série.')
      } catch { setNotice('Não foi possível carregar os episódios.') }
      return
    }
    if (tab === 'movies') { setSelected(item); setEpisodesOpen(false); return }
    const path = tab === 'live' ? 'live' : 'movie'
    const ext = tab === 'live' ? 'ts' : (item.container_extension || 'mp4')
    setPlayer({title:titleOf(item),channelId:tab === 'live' ? idOf(item) : null,url:SERVER + '/' + path + '/' + encodeURIComponent(username.trim()) + '/' + encodeURIComponent(password) + '/' + idOf(item) + '.' + ext})
  }
  function playSelectedMovie() {
    if (!selected || tab !== 'movies') return
    const ext = selected.container_extension || 'mp4'
    setPlayer({title:titleOf(selected),url:SERVER + '/movie/' + encodeURIComponent(username.trim()) + '/' + encodeURIComponent(password) + '/' + idOf(selected) + '.' + ext})
  }
  function playEpisode(ep) {
    const ext = ep.container_extension || 'mp4'
    setPlayer({title:titleOf(selected) + ' • ' + titleOf(ep),url:SERVER + '/series/' + encodeURIComponent(username.trim()) + '/' + encodeURIComponent(password) + '/' + idOf(ep) + '.' + ext})
  }

  if (!logged) return <main className="login-screen"><div className="login-card"><div className="brand-mark">D</div><div className="brand">DUNA <span>TV</span></div><p className="muted">Seu entretenimento em um só lugar.</p><form onSubmit={login}><label>Usuário<input autoComplete="username" value={username} onChange={e=>setUsername(e.target.value)} placeholder="Digite seu usuário" /></label><label>Senha<input autoComplete="current-password" type="password" value={password} onChange={e=>setPassword(e.target.value)} placeholder="Digite sua senha" /></label>{notice && <div className="notice">{notice}</div>}<button className="primary full" disabled={busy}>{busy ? 'CONECTANDO…' : 'ENTRAR'}</button></form><small>Servidor configurado automaticamente</small></div></main>

  return <div className="app-shell">
    <aside className="sidebar"><div className="sidebar-logo">D</div>{TABS.map(t=><button key={t.id} className={'nav-item '+(tab===t.id?'active':'')} onClick={()=>{setTab(t.id);setCategory('all');setSelected(null);setNotice('')}}><span>{t.icon}</span><small>{t.label}</small></button>)}<button className="logout" onClick={()=>{localStorage.removeItem('duna_tv_username');localStorage.removeItem('duna_tv_password');setLogged(false);setPassword('');setUsername('');setItems([]);setPlayer(null)}}>Sair</button></aside>
    <main className="main-area"><header className="topbar"><div><div className="eyebrow">DUNA TV</div><h1>{TABS.find(t=>t.id===tab)?.label}</h1></div><div className="user-pill">● Conectado</div></header>
      {tab === 'home' ? (
        <section className="welcome">
          <div className="hero-copy">
            <span className="eyebrow">BEM-VINDO</span>
            <h2>Seu próximo entretenimento começa aqui.</h2>
            <p>Escolha uma categoria no menu para assistir aos seus canais, filmes e séries.</p>
            <button className="primary" onClick={() => setTab('live')}>ASSISTIR TV AO VIVO</button>
          </div>
          <div className="hero-art">
            <div className="hero-orb">D</div>
            <div className="hero-light"></div>
          </div>
        </section>
      ) : tab === 'live' ? (
        <section className="live-layout">
          <aside className="category-panel live-categories" style={{ width: categoryWidth }}>
            <h3>CATEGORIAS</h3>
            <button className={'category ' + (category === 'all' ? 'chosen' : '')} onClick={() => setCategory('all')}>Todos</button>
            {categories.map(c => (
              <button key={c.category_id} className={'category ' + (category === String(c.category_id) ? 'chosen' : '')} onClick={() => setCategory(String(c.category_id))}>{c.category_name}</button>
            ))}
          </aside>
          <section className="channel-panel">
            <div className="content-heading"><h2>{categoryName}</h2><span>{items.length} canais</span></div>
            {notice && <div className="notice inline-notice">{notice}</div>}
            {loading ? <div className="empty">Carregando canais…</div> : items.map(item => (
              <button key={idOf(item)} className={'channel-row ' + (player?.channelId === idOf(item) ? 'playing' : '')} onClick={() => openItem(item)}>
                <span className="channel-number">▶</span>
                <span className="channel-name">{titleOf(item)}</span>
                {player?.channelId === idOf(item) && <span className="live-dot">●</span>}
              </button>
            ))}
          </section>
          <section className="live-stage">
            {player?.channelId ? (
              <>
                <VideoPlayer inline live source={player.url} title={player.title} onClose={() => setPlayer(null)} />
                <section className="epg-panel">
                  <h2 className="epg-channel-title">{player.title}</h2>
                  <div className="epg-title">PROGRAMAÇÃO</div>
                  {epgLoading ? <div className="epg-empty">Carregando programação…</div> : epg.length ? epg.map((p, i) => (
                    <article className="epg-item" key={p.id || i}>
                      <div className="epg-time">{p.start || ''}{p.end ? ' – ' + p.end : ''}</div>
                      <strong>{p.title ? decodeURIComponentSafe(p.title) : 'Programação'}</strong>
                      {p.description && <p>{decodeURIComponentSafe(p.description)}</p>}
                    </article>
                  )) : <div className="epg-empty">Informações de programação indisponíveis para este canal.</div>}
                </section>
              </>
            ) : (
              <div className="live-placeholder">
                <div className="placeholder-play">▶</div>
                <strong>Selecione um canal</strong>
                <span>O player e a programação aparecerão aqui.</span>
              </div>
            )}
          </section>
        </section>
      ) : (
        <section className="catalog-layout">
          <aside className="category-panel" style={{ width: categoryWidth }}>
            <h3>CATEGORIAS</h3>
            <button className={'category ' + (category === 'all' ? 'chosen' : '')} onClick={() => setCategory('all')}>Todos</button>
            {categories.map(c => (
              <button key={c.category_id} className={'category ' + (category === String(c.category_id) ? 'chosen' : '')} onClick={() => setCategory(String(c.category_id))}>{c.category_name}</button>
            ))}
          </aside>
          <section className="content-panel">
            <div className="content-heading"><h2>{categoryName}</h2><span>{items.length} itens</span></div>
            {notice && <div className="notice inline-notice">{notice}</div>}
            {loading ? (
              <div className="empty">Carregando catálogo…</div>
            ) : (
              <div className="media-grid">
                {items.map(item => (
                  <button className="media-card" key={idOf(item)} onClick={() => openItem(item)}>
                    <div className="poster">
                      {imageOf(item) ? <img src={imageOf(item)} loading="lazy" /> : <div className="poster-placeholder">DUNA</div>}
                      <span className="play-badge">▶</span>
                    </div>
                    <strong>{titleOf(item)}</strong>
                  </button>
                ))}
              </div>
            )}
          </section>
          <section className="catalog-stage">
            {selected ? (
              <div className="selected-details">
                <div className="selected-poster">{imageOf(selected) ? <img src={imageOf(selected)} /> : <div className="poster-placeholder">DUNA</div>}</div>
                <h2>{titleOf(selected)}</h2>
                <p>{selected.plot || selected.overview || selected.description || 'Informações deste conteúdo.'}</p>
                {tab === 'movies' && <button className="detail-play" onClick={playSelectedMovie}>▶  ASSISTIR AGORA</button>}
                {tab === 'series' && <button className="episodes-toggle" onClick={() => setEpisodesOpen(v => !v)}>⋯ <span>{episodesOpen ? 'Fechar episódios' : 'Ver episódios'}</span></button>}
                {tab === 'series' && episodesOpen && <div className="episodes-overlay">{episodes.map(ep => <button key={idOf(ep)} className="episode-row" onClick={() => playEpisode(ep)}><span>▶</span><div><strong>{titleOf(ep)}</strong><small>Episódio {ep.episode_num || ''}</small></div></button>)}</div>}
              </div>
            ) : <div className="catalog-hint">Selecione um filme ou série para ver a capa e as informações.</div>}
          </section>
        </section>
      )}
    </main>
    {player && tab !== 'live' && <VideoPlayer mini live={Boolean(player.channelId)} source={player.url} title={player.title} onClose={() => setPlayer(null)} />}
  </div>
}
