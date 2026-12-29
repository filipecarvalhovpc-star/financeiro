# App Android "Financeiro Ágape"

Casca nativa (WebView) da plataforma em `../index.html`, com a biometria do aparelho
(BiometricPrompt, BIOMETRIC_WEAK | DEVICE_CREDENTIAL: aceita o reconhecimento facial
simples do desbloqueio, com o PIN do aparelho como reserva). A página fala com a casca
pela ponte `window.AgapeNative` (autenticar, disponivel, imprimir).

Build: `gradle assembleRelease` com `local.properties` (sdk.dir) e a variável KS_PASS.
A chave de assinatura (agape-financeiro.jks) e a senha dela NÃO ficam aqui: estão na pasta
"Gestão Financeira AD Ágape" do Google Drive. Use sempre a mesma chave, senão o Android
não aceita a atualização por cima.
