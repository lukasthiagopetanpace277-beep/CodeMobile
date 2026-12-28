package com.example.data

object SampleWorkspace {
    const val WORKSPACE_NAME = "meu-projeto-web"

    val initialFiles: Map<String, String> = linkedMapOf(
        "index.html" to """
<!DOCTYPE html>
<html lang="pt-BR">
<head>
  <meta charset="UTF-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>Painel Interativo</title>
  <link rel="stylesheet" href="style.css" />
</head>
<body>
  <main class="container">
    <div class="badge">CodeMobile Live Preview</div>
    <h1>Olá, Desenvolvedor!</h1>
    <p class="subtitle">
      Edite <code>index.html</code>, <code>style.css</code> ou <code>app.js</code>
      e clique em <strong>Executar</strong> para ver as mudanças instantaneamente.
    </p>

    <section class="card">
      <div class="counter-label">Contador de Cliques</div>
      <div id="contador" class="counter-value">0</div>
      <div class="actions">
        <button id="btn-dec" class="btn secondary">−1</button>
        <button id="btn-reset" class="btn secondary">Zerar</button>
        <button id="btn-inc" class="btn primary">+1</button>
      </div>
    </section>

    <section class="card clock-card">
      <div class="counter-label">Relógio Local</div>
      <div id="relogio" class="clock">--:--:--</div>
    </section>
  </main>

  <script src="src/utils.js"></script>
  <script src="app.js"></script>
</body>
</html>
""".trimStart(),

        "style.css" to """
:root {
  --bg: #141824;
  --card: #1d2333;
  --border: #2b354d;
  --accent: #0078d4;
  --accent-hover: #1e8fe6;
  --text: #e6edf3;
  --muted: #8b949e;
}

* {
  box-sizing: border-box;
  margin: 0;
  padding: 0;
}

body {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", sans-serif;
  background: radial-gradient(circle at top, #1d2b45 0%, var(--bg) 60%);
  color: var(--text);
  min-height: 100vh;
  display: flex;
  justify-content: center;
  padding: 28px 18px;
}

.container {
  width: 100%;
  max-width: 420px;
}

.badge {
  display: inline-block;
  padding: 6px 12px;
  border-radius: 999px;
  background: rgba(0, 120, 212, 0.2);
  border: 1px solid rgba(55, 148, 255, 0.45);
  color: #58a6ff;
  font-size: 12px;
  font-weight: 600;
  margin-bottom: 14px;
}

h1 {
  font-size: 28px;
  margin-bottom: 8px;
  letter-spacing: -0.02em;
}

.subtitle {
  color: var(--muted);
  font-size: 14px;
  line-height: 1.5;
  margin-bottom: 22px;
}

code {
  background: #222a3d;
  padding: 2px 6px;
  border-radius: 6px;
  color: #9cdcfe;
  font-size: 13px;
}

.card {
  background: var(--card);
  border: 1px solid var(--border);
  border-radius: 16px;
  padding: 20px;
  margin-bottom: 14px;
  text-align: center;
}

.counter-label {
  color: var(--muted);
  font-size: 12px;
  text-transform: uppercase;
  letter-spacing: 0.08em;
  margin-bottom: 8px;
}

.counter-value {
  font-size: 52px;
  font-weight: 700;
  color: #4ec9b0;
  margin-bottom: 16px;
}

.clock {
  font-size: 30px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: #dcdcaa;
}

.actions {
  display: flex;
  gap: 10px;
  justify-content: center;
}

.btn {
  border: none;
  border-radius: 10px;
  padding: 11px 20px;
  font-size: 15px;
  font-weight: 600;
  cursor: pointer;
  transition: transform 0.1s ease, background 0.15s ease;
}

.btn:active {
  transform: scale(0.96);
}

.btn.primary {
  background: var(--accent);
  color: #fff;
}

.btn.secondary {
  background: #283147;
  color: var(--text);
}
""".trimStart(),

        "app.js" to """
// Script principal do projeto web
let total = 0;

const contadorEl = document.getElementById("contador");
const relogioEl = document.getElementById("relogio");

function atualizarTela() {
  contadorEl.textContent = String(total);
  console.log("Contador atualizado:", total);
}

document.getElementById("btn-inc").addEventListener("click", () => {
  total += 1;
  atualizarTela();
});

document.getElementById("btn-dec").addEventListener("click", () => {
  total -= 1;
  atualizarTela();
});

document.getElementById("btn-reset").addEventListener("click", () => {
  total = 0;
  console.warn("Contador zerado pelo usuário.");
  atualizarTela();
});

function tick() {
  if (relogioEl) {
    relogioEl.textContent = formatarHora(new Date());
  }
}

tick();
setInterval(tick, 1000);
console.log("App iniciado com sucesso!");
""".trimStart(),

        "src/utils.js" to """
/**
 * Funções utilitárias compartilhadas
 */
function formatarHora(data) {
  const pad = (n) => String(n).padStart(2, "0");
  return `${'$'}{pad(data.getHours())}:${'$'}{pad(data.getMinutes())}:${'$'}{pad(data.getSeconds())}`;
}

function somar(a, b) {
  return a + b;
}

// TODO: Adicionar suporte a fuso horário personalizado
""".trimStart(),

        "Main.kt" to """
package br.com.exemplo

import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking

data class Tarefa(
    val id: Int,
    val titulo: String,
    val concluida: Boolean = false
)

fun main() = runBlocking {
    val tarefas = listOf(
        Tarefa(1, "Criar projeto no CodeMobile", true),
        Tarefa(2, "Explorar o destaque de sintaxe"),
        Tarefa(3, "Testar o terminal integrado")
    )

    println("Total de tarefas: ${'$'}{tarefas.size}")
    tarefas.forEach { tarefa ->
        val status = if (tarefa.concluida) "[x]" else "[ ]"
        println("${'$'}status ${'$'}{tarefa.id} - ${'$'}{tarefa.titulo}")
        delay(120)
    }
}
""".trimStart(),

        "script.py" to """
# Exemplo em Python
from dataclasses import dataclass

@dataclass
class Desenvolvedor:
    nome: str
    linguagem: str
    cafe: int = 2

def saudar(dev: Desenvolvedor) -> str:
    return f"Olá, {dev.nome}! Hora de codar em {dev.linguagem}."

if __name__ == "__main__":
    equipe = [
        Desenvolvedor("Ana", "Kotlin", 3),
        Desenvolvedor("Lucas", "TypeScript", 2),
        Desenvolvedor("Marina", "Python", 4),
    ]

    for membro in equipe:
        print(saudar(membro))
""".trimStart(),

        "dados.json" to """
{
  "projeto": "meu-projeto-web",
  "versao": "1.0.0",
  "temaPadrao": "Dark Modern",
  "linguagens": [
    "HTML",
    "CSS",
    "JavaScript",
    "Kotlin",
    "Python",
    "JSON",
    "Markdown"
  ],
  "config": {
    "autoSave": false,
    "tabSize": 2,
    "wordWrap": false
  }
}
""".trimStart(),

        "README.md" to """
# CodeMobile

Bem-vindo ao seu editor de código inspirado no **VS Code** para Android!

## Principais Recursos

- **Explorador de Arquivos**: crie, renomeie, duplique, delete, importe e exporte arquivos reais no dispositivo.
- **Destaque de Sintaxe**: Kotlin, Java, JavaScript, TypeScript, Python, HTML, CSS, JSON, XML, SQL, Bash e Markdown.
- **Barra de Símbolos**: atalhos rápidos para `Tab`, `{ }`, `( )`, `[ ]`, `=>`, `;` e navegação de cursor.
- **Pesquisa Global**: encontre texto em todos os arquivos do projeto e salte direto para a linha.
- **Controle Local de Alterações**: compare diferenças linha a linha (Diff), descarte alterações ou salve pontos de controle.
- **Terminal Integrado**: comandos reais sobre o workspace (`ls`, `cd`, `cat`, `touch`, `mkdir`, `rm`, `grep`, `open`, `run`, `help`).
- **Pré-visualização ao Vivo**: execute `index.html` com CSS/JS combinados e veja o `console.log` na aba **Saída**.
- **Paleta de Comandos**: toque no ícone de busca de comandos no topo para acessar qualquer ação rapidamente.

## Dica Rápida

Abra `index.html` e toque no botão **Executar** (▶) para testar a interface interativa ao vivo!
""".trimStart()
    )
}
