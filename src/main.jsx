import React from 'react'
import { createRoot } from 'react-dom/client'
import App from './App.jsx'
import './style.css'

function showStartupError(title, detail) {
  const root = document.getElementById('root')
  if (!root) return
  root.innerHTML = ''
  const panel = document.createElement('main')
  panel.style.cssText = 'min-height:100vh;box-sizing:border-box;padding:32px 22px;background:#100d0e;color:#fff;font-family:Arial,sans-serif;display:flex;flex-direction:column;justify-content:center;'
  const heading = document.createElement('h1')
  heading.textContent = 'DUNA TV'
  heading.style.color = '#d6ad50'
  const message = document.createElement('h2')
  message.textContent = title
  const explanation = document.createElement('p')
  explanation.textContent = 'O aplicativo encontrou um erro ao iniciar. Envie esta mensagem para o suporte:'
  const output = document.createElement('pre')
  output.style.cssText = 'white-space:pre-wrap;overflow-wrap:anywhere;background:#211c1e;padding:14px;border-radius:8px;color:#ffd98a;font-size:13px;'
  output.textContent = String(detail || 'Erro sem detalhes').slice(0, 3000)
  panel.append(heading, message, explanation, output)
  root.append(panel)
}

window.addEventListener('error', event => {
  if (event.message) showStartupError('Falha ao executar o aplicativo', event.message + (event.filename ? '\n' + event.filename + ':' + event.lineno : ''))
})

window.addEventListener('unhandledrejection', event => {
  showStartupError('Falha interna do aplicativo', event.reason?.stack || event.reason?.message || String(event.reason))
})

class StartupErrorBoundary extends React.Component {
  constructor(props) {
    super(props)
    this.state = { error: null }
  }

  static getDerivedStateFromError(error) {
    return { error }
  }

  componentDidCatch(error) {
    showStartupError('Erro ao montar a tela inicial', error?.stack || error?.message || String(error))
  }

  render() {
    if (this.state.error) return null
    return this.props.children
  }
}

if ('serviceWorker' in navigator) {
  window.addEventListener('load', () => {
    navigator.serviceWorker.register('/sw.js').catch(error => console.warn('Service Worker:', error))
  })
}

const rootElement = document.getElementById('root')
if (!rootElement) {
  showStartupError('Elemento principal não encontrado', 'O arquivo index.html não contém o elemento #root.')
} else {
  try {
    createRoot(rootElement).render(
      <React.StrictMode>
        <StartupErrorBoundary>
          <App />
        </StartupErrorBoundary>
      </React.StrictMode>
    )
  } catch (error) {
    showStartupError('Não foi possível iniciar o aplicativo', error?.stack || error?.message || String(error))
  }
}
