const $ = (selector) => document.querySelector(selector);
const sessionId = localStorage.getItem('helpdesk-session') || crypto.randomUUID();
localStorage.setItem('helpdesk-session', sessionId);

const messages = $('#messages');
const sources = $('#sources');
const approval = $('#approval');
const toolBadge = $('#toolBadge');
let sending = false;
let composing = false;

document.querySelectorAll('[data-question]').forEach(button => {
  button.addEventListener('click', () => {
    $('#question').value = button.dataset.question;
    $('#question').focus();
  });
});

$('#chatForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  // Prevent a second submit while the previous SSE response is still open.
  if (sending) return;
  const question = $('#question').value.trim();
  if (!question) return;
  sending = true;
  addMessage('user', question);
  $('#question').value = '';
  $('#sendButton').disabled = true;
  const target = addMessage('assistant', '');
  resetEvidence();
  try {
    const response = await fetch('/api/chat/stream', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-User-Id': currentUser() },
      body: JSON.stringify({ question, sessionId })
    });
    if (!response.ok) throw new Error(await problemMessage(response));
    await readSse(response, (name, data) => {
      if (name === 'token') {
        target.textContent += data.content || '';
        messages.scrollTop = messages.scrollHeight;
      }
      if (name === 'sources') renderEvidence(data);
    });
  } catch (error) {
    target.closest('.message').classList.add('error');
    target.textContent = error.message || '요청을 처리하지 못했습니다.';
  } finally {
    sending = false;
    $('#sendButton').disabled = false;
    $('#question').focus();
  }
});

$('#question').addEventListener('compositionstart', () => {
  composing = true;
});

$('#question').addEventListener('compositionend', () => {
  // Let the IME finish committing the final Korean syllable before Enter can submit.
  setTimeout(() => { composing = false; }, 0);
});

$('#question').addEventListener('keydown', (event) => {
  // Korean/Chinese/Japanese IMEs may emit Enter twice: once to commit the
  // composition and once as a form key. Never submit the former.
  if (event.isComposing || event.keyCode === 229 || composing) return;
  if (event.key === 'Enter' && !event.shiftKey && !sending) {
    event.preventDefault();
    $('#chatForm').requestSubmit();
  }
});

$('#clearButton').addEventListener('click', async () => {
  await fetch('/api/chat/memory', {
    method: 'DELETE',
    headers: { 'X-User-Id': currentUser(), 'X-Session-Id': sessionId }
  });
  messages.replaceChildren();
  addMessage('assistant', '대화 메모리를 초기화했습니다. 새 질문을 해 주세요.');
  resetEvidence();
});

$('#uploadForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = new FormData();
  form.append('file', $('#documentFile').files[0]);
  if ($('#documentTitle').value) form.append('title', $('#documentTitle').value);
  await adminRequest('/api/admin/documents', { method: 'POST', body: form });
});

$('#inspectForm').addEventListener('submit', async (event) => {
  event.preventDefault();
  const query = encodeURIComponent($('#inspectQuery').value);
  await adminRequest(`/api/admin/chunks?q=${query}&topK=5`, { method: 'GET' });
});

async function adminRequest(url, options) {
  const response = await fetch(url, {
    ...options,
    headers: { ...(options.headers || {}), 'X-Admin-Token': $('#adminToken').value }
  });
  const data = await response.json();
  $('#adminResult').textContent = JSON.stringify(data, null, 2);
}

function addMessage(role, text) {
  const article = document.createElement('article');
  article.className = `message ${role}`;
  const avatar = document.createElement('div');
  avatar.className = 'avatar';
  avatar.textContent = role === 'user' ? 'ME' : 'AI';
  const bubble = document.createElement('div');
  bubble.className = 'bubble';
  bubble.textContent = text;
  article.append(avatar, bubble);
  messages.append(article);
  messages.scrollTop = messages.scrollHeight;
  return bubble;
}

function renderEvidence(data) {
  const used = Boolean(data.toolUsed);
  toolBadge.textContent = used ? '도구 사용됨' : '도구 미사용';
  toolBadge.className = `badge ${used ? '' : 'muted'}`;
  sources.replaceChildren();
  if (!data.sources?.length) {
    sources.className = 'empty';
    sources.textContent = '이 답변에는 표시할 문서 출처가 없습니다.';
  } else {
    sources.className = '';
    data.sources.forEach(item => {
      const box = document.createElement('div');
      box.className = 'source';
      const title = document.createElement('strong');
      title.textContent = item.title;
      const meta = document.createElement('span');
      meta.textContent = `${item.document} · ${item.version} · score ${item.score}`;
      box.append(title, meta);
      sources.append(box);
    });
  }
  renderApproval(data.pendingApproval);
}

function renderApproval(pending) {
  approval.replaceChildren();
  if (!pending) {
    approval.className = 'empty';
    approval.textContent = '현재 승인 대기 중인 작업이 없습니다.';
    return;
  }
  approval.className = 'approval-box';
  const text = document.createElement('div');
  text.textContent = `${pending.action} · ${pending.status}\n요청 ${pending.requestId}`;
  const button = document.createElement('button');
  button.textContent = '담당자 승인';
  button.addEventListener('click', async () => {
    const response = await fetch(`/api/tickets/approve?requestId=${encodeURIComponent(pending.requestId)}`, {
      method: 'POST', headers: { 'X-Admin-Token': $('#adminToken').value }
    });
    if (!response.ok) return alert(await problemMessage(response));
    const ticket = await response.json();
    text.textContent = `${pending.action} 티켓이 승인되어 ${ticket.status} 상태가 되었습니다.`;
    button.remove();
  });
  approval.append(text, button);
}

function resetEvidence() {
  toolBadge.textContent = '처리 중';
  toolBadge.className = 'badge muted';
  sources.className = 'empty';
  sources.textContent = '근거를 확인하고 있습니다…';
  approval.className = 'empty';
  approval.textContent = '통제 작업 여부를 확인하고 있습니다…';
}

async function readSse(response, onEvent) {
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';
  while (true) {
    const { value, done } = await reader.read();
    buffer += decoder.decode(value || new Uint8Array(), { stream: !done }).replaceAll('\r\n', '\n');
    const blocks = buffer.split('\n\n');
    buffer = blocks.pop() || '';
    for (const block of blocks) {
      let name = 'message';
      const data = [];
      for (const line of block.split('\n')) {
        if (line.startsWith('event:')) name = line.slice(6).trim();
        if (line.startsWith('data:')) data.push(line.slice(5).trimStart());
      }
      if (data.length) onEvent(name, JSON.parse(data.join('\n')));
    }
    if (done) break;
  }
}

async function problemMessage(response) {
  try {
    const problem = await response.json();
    return problem.detail || problem.title || `HTTP ${response.status}`;
  } catch {
    return `HTTP ${response.status}`;
  }
}

function currentUser() {
  return $('#userId').value.trim() || 'demo-user';
}

resetEvidence();
