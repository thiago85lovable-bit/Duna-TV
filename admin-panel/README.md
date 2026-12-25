# Duna TV — Painel de atualizações

Painel web separado do aplicativo Android. Não altera a APK atual. O painel guarda os APKs publicados, mantém histórico e fornece um endpoint público de consulta para o aplicativo.

## Requisitos
- Node.js 18 ou superior
- HTTPS recomendado para uso público
- A mesma chave de assinatura Android usada na APK instalada pelos clientes

## Instalação na VPS
1. Copie esta pasta para `/opt/duna-tv-admin`.
2. Execute `npm install --omit=dev`.
3. Copie `.env.example` para `.env` e defina uma senha administrativa forte e um SESSION_SECRET aleatório de pelo menos 32 caracteres.
4. Configure `PUBLIC_BASE_URL` com o endereço HTTPS definitivo do painel.
5. Execute com um gerenciador de processos (systemd ou PM2) e coloque Nginx/HTTPS na frente.
6. Mantenha `data/` e `storage/` em disco persistente e faça backup.

## Endpoints
- `GET /api/update/latest`: metadados da versão ativa (público, para o app).
- `GET /api/update/download/:id`: baixa a APK publicada.
- `GET /api/admin/csrf`: inicia sessão e fornece token CSRF.
- `POST /api/admin/login`: autenticação administrativa.
- `GET /api/admin/releases`: histórico (autenticado).
- `POST /api/admin/releases`: publica APK (autenticado e protegido por CSRF).

## Atenção à assinatura Android
Uma atualização instalada por cima só funciona se a APK nova usar o mesmo applicationId (`com.dunatv.app`) e a mesma chave de assinatura da APK distribuída anteriormente. O código da versão precisa aumentar. O Android ainda apresenta a confirmação/fluxo de instalação do sistema; o app não pode instalar silenciosamente sem permissões especiais.

O endpoint já está preparado para a integração Android, mas a verificação automática e a tela de atualização dentro da APK são uma etapa separada e ainda precisam ser implementadas e testadas.
