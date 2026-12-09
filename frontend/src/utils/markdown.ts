function escapeHtml(value: string): string {
  const entities: Record<string, string> = {
    '&': '&amp;',
    '<': '&lt;',
    '>': '&gt;',
    '"': '&quot;',
    "'": '&#39;',
  }
  return value.replace(/[&<>"']/g, (char) => entities[char] ?? char)
}

function inline(value: string): string {
  return value
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/`([^`]+)`/g, '<code>$1</code>')
}

function splitRow(line: string): string[] {
  return line
    .replace(/^\s*\|/, '')
    .replace(/\|\s*$/, '')
    .split('|')
    .map((cell) => cell.trim())
}

function isTableSeparator(line: string): boolean {
  return line.includes('|') && /^\s*\|?[\s:|-]+\|?\s*$/.test(line)
}

function isTableStart(lines: string[], idx: number): boolean {
  const current = lines[idx] ?? ''
  const next = lines[idx + 1] ?? ''
  return current.includes('|') && isTableSeparator(next)
}

/**
 * 轻量 Markdown 渲染：先整体转义再加标签，避免把模型输出当 HTML 执行。
 * 支持标题、代码块、列表、引用、表格、加粗与行内代码，覆盖诊断报告所需语法。
 */
export function renderMarkdown(markdown: string): string {
  const lines = markdown.replace(/\r\n/g, '\n').split('\n')
  const blocks: string[] = []
  let index = 0
  let openListTag: 'ul' | 'ol' | null = null

  const closeList = (): void => {
    if (openListTag) {
      blocks.push(`</${openListTag}>`)
      openListTag = null
    }
  }

  const startList = (tag: 'ul' | 'ol'): void => {
    if (openListTag === tag) return
    closeList()
    blocks.push(`<${tag}>`)
    openListTag = tag
  }

  while (index < lines.length) {
    const line = escapeHtml(lines[index] ?? '')

    if (/^\s*$/.test(line)) {
      closeList()
      index += 1
      continue
    }

    if (/^\s*```/.test(line)) {
      closeList()
      const codeLines: string[] = []
      index += 1
      while (index < lines.length) {
        const current = escapeHtml(lines[index] ?? '')
        if (/^\s*```\s*$/.test(current)) {
          index += 1
          break
        }
        codeLines.push(current)
        index += 1
      }
      blocks.push(`<pre><code>${codeLines.join('\n')}</code></pre>`)
      continue
    }

    const heading = /^(#{1,6})\s+(.*)$/.exec(line)
    if (heading) {
      closeList()
      const level = Math.min(6, (heading[1] ?? '#').length)
      blocks.push(`<h${level}>${inline(heading[2] ?? '')}</h${level}>`)
      index += 1
      continue
    }

    if (/^&gt;\s?/.test(line)) {
      closeList()
      const quoted: string[] = []
      while (index < lines.length) {
        const current = escapeHtml(lines[index] ?? '')
        if (!/^&gt;\s?/.test(current)) break
        quoted.push(inline(current.replace(/^&gt;\s?/, '')))
        index += 1
      }
      blocks.push(`<blockquote>${quoted.join('<br>')}</blockquote>`)
      continue
    }

    if (isTableStart(lines, index)) {
      closeList()
      const headers = splitRow(line)
      index += 2
      const rows: string[][] = []
      while (index < lines.length) {
        const current = escapeHtml(lines[index] ?? '')
        if (/^\s*$/.test(current) || !current.includes('|')) break
        rows.push(splitRow(current))
        index += 1
      }
      const head = headers.map((cell) => `<th>${inline(cell)}</th>`).join('')
      const body = rows
        .map((row) => `<tr>${row.map((cell) => `<td>${inline(cell)}</td>`).join('')}</tr>`)
        .join('')
      blocks.push(`<table><thead><tr>${head}</tr></thead><tbody>${body}</tbody></table>`)
      continue
    }

    if (/^\s*[-*]\s+/.test(line)) {
      startList('ul')
      blocks.push(`<li>${inline(line.replace(/^\s*[-*]\s+/, ''))}</li>`)
      index += 1
      continue
    }

    if (/^\s*\d+\.\s+/.test(line)) {
      startList('ol')
      blocks.push(`<li>${inline(line.replace(/^\s*\d+\.\s+/, ''))}</li>`)
      index += 1
      continue
    }

    closeList()
    const paragraph: string[] = [inline(line)]
    index += 1
    while (index < lines.length) {
      const current = escapeHtml(lines[index] ?? '')
      if (
        /^\s*$/.test(current) ||
        /^\s*```/.test(current) ||
        /^(#{1,6})\s+/.test(current) ||
        /^\s*[-*]\s+/.test(current) ||
        /^\s*\d+\.\s+/.test(current) ||
        /^&gt;\s?/.test(current) ||
        isTableStart(lines, index)
      ) {
        break
      }
      paragraph.push(inline(current))
      index += 1
    }
    blocks.push(`<p>${paragraph.join('<br>')}</p>`)
  }

  closeList()
  return blocks.join('\n')
}
