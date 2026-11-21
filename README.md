# A.R.I.A

Assistente Android local que abre apps e controla o celular.

## Camadas
- `AriaAccessibilityService` — mãos: lê a tela, toca, digita, rola
- `Brain` — cérebro: `RuleBrain` agora, `LocalLlmBrain` (MediaPipe + modelo pequeno) depois
- `Tools` — ferramentas: abrir app, clicar, digitar, alarme, voltar, início, ler tela
- `Memory` + `Orchestrator` — memória local e a cola que liga tudo

## Como compilar pelo celular (sem PC)
1. Cria uma conta no GitHub e um repositório novo (privado serve).
2. Sobe os arquivos desta pasta (site do GitHub > Add file > Upload files, mantendo a pasta .github).
3. Aba Actions > Build APK > Run workflow. Espera uns 5 a 10 minutos.
4. Abre a execução concluída, baixa o artefato aria-apk, extrai o zip e instala o app-debug.apk.
5. Se o Android pedir, libera "instalar apps desconhecidos" pro navegador ou gerenciador de arquivos.

## Como rodar no PC
1. Abre a pasta no Android Studio (ele gera o Gradle wrapper sozinho) e espera o sync.
2. Liga a depuração USB no A22 e dá Run.
3. No app, toca em "Ativar acessibilidade" e liga a Aria.
4. Testa: "abrir whatsapp", "voltar", "rolar pra baixo", "alarme 7h30".

## Próximos passos
1. `LocalLlmBrain` com MediaPipe LLM (Gemma 1B / Qwen 0.5B quantizado)
2. Voz: reconhecimento de fala + resposta falada
3. Mais ferramentas (mensagens, busca, arquivos)
4. Memória em SQLite
