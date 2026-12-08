const orbCanvas = document.getElementById('orbCanvas');
const orbCtx = orbCanvas.getContext('2d');
const footstepsCanvas = document.getElementById('footstepsCanvas');
const footCtx = footstepsCanvas.getContext('2d');

const chatFeed = document.getElementById('chatFeed');
const promptInput = document.getElementById('promptInput');
const sendBtn = document.getElementById('sendBtn');
const micBtn = document.getElementById('micBtn');
const stopVoiceBtn = document.getElementById('stopVoiceBtn');
const newChatBtn = document.getElementById('newChatBtn');
const orbStatus = document.getElementById('orbStatus');
const telemetryText = document.getElementById('telemetryText');
const memoryInput = document.getElementById('memoryInput');
const addMemoryBtn = document.getElementById('addMemoryBtn');
const memoryList = document.getElementById('memoryList');
const footstepsCard = document.getElementById('footstepsCard');
const footstepsLabel = document.getElementById('footstepsLabel');
const footstepsTrail = document.getElementById('footstepsTrail');
const confirmCard = document.getElementById('confirmCard');
const confirmSummary = document.getElementById('confirmSummary');
const confirmActionBtn = document.getElementById('confirmActionBtn');
const cancelActionBtn = document.getElementById('cancelActionBtn');

let messages = JSON.parse(localStorage.getItem('bip_desktop_messages') || '[]');
let memories = JSON.parse(localStorage.getItem('bip_desktop_memories') || '[]');
let orbPhase = 'IDLE';
let pendingAction = null;
let stepStartTime = performance.now();

function renderMessages() {
  chatFeed.innerHTML = '';
  if (!messages.length) {
    const welcome = document.createElement('div');
    welcome.className = 'msg assistant';
    welcome.textContent = 'Hello! I am BIP for Windows. Press Ctrl+Shift+B anytime to summon me, ask questions, or launch Windows tools.';
    chatFeed.appendChild(welcome);
  } else {
    for (const m of messages) {
      const el = document.createElement('div');
      el.className = `msg ${m.role}`;
      el.textContent = m.content;
      chatFeed.appendChild(el);
    }
  }
  chatFeed.scrollTop = chatFeed.scrollHeight;
}

function renderMemories() {
  memoryList.innerHTML = '';
  memories.forEach((mem, idx) => {
    const li = document.createElement('li');
    const span = document.createElement('span');
    span.textContent = mem;
    const del = document.createElement('button');
    del.className = 'btn-outline';
    del.textContent = '×';
    del.style.padding = '2px 7px';
    del.onclick = () => {
      memories.splice(idx, 1);
      localStorage.setItem('bip_desktop_memories', JSON.stringify(memories));
      renderMemories();
    };
    li.appendChild(span);
    li.appendChild(del);
    memoryList.appendChild(li);
  });
}

function showFootsteps(stepLabel, trail = []) {
  footstepsCard.classList.remove('hidden');
  footstepsLabel.textContent = stepLabel;
  footstepsTrail.innerHTML = '';
  for (const t of trail) {
    const pill = document.createElement('span');
    pill.className = 'step-pill';
    pill.textContent = `✓ ${t}`;
    footstepsTrail.appendChild(pill);
  }
}

function hideFootsteps() {
  footstepsCard.classList.add('hidden');
}

function detectDesktopAction(text) {
  const lower = text.trim().toLowerCase();
  const openMatch = lower.match(/^open\s+([a-z0-9._-]+(?:\.[a-z]{2,})?)/i);
  if (openMatch) {
    const target = openMatch[1];
    if (target.includes('.')) {
      return { type: 'OPEN_URL', url: target, summary: `Open website https://${target}` };
    }
    return { type: 'OPEN_APP', appName: target, summary: `Launch Windows app "${target}"` };
  }
  const searchMatch = lower.match(/^(?:search(?:\s+for)?|google)\s+(.+)/i);
  if (searchMatch) {
    return { type: 'WEB_SEARCH', query: searchMatch[1], summary: `Search web for "${searchMatch[1]}"` };
  }
  return null;
}

async function handlePrompt(rawText, speakReply = false) {
  const text = rawText.trim();
  if (!text) return;
  messages.push({ role: 'user', content: text });
  localStorage.setItem('bip_desktop_messages', JSON.stringify(messages));
  renderMessages();

  orbPhase = 'THINKING';
  orbStatus.textContent = 'Thinking...';
  const trail = [];
  showFootsteps('Understanding intent...', trail);

  const action = detectDesktopAction(text);
  if (action) {
    trail.push('Detected Windows action');
    showFootsteps('Awaiting your confirmation...', trail);
    pendingAction = action;
    confirmSummary.textContent = `Confirm Windows action: ${action.summary}`;
    confirmCard.classList.remove('hidden');
    orbPhase = 'IDLE';
    orbStatus.textContent = 'Confirm action below';
    hideFootsteps();
    return;
  }

  trail.push('Loaded personal memory');
  showFootsteps('Typing response...', trail);

  const result = await window.bipDesktop.chat({
    prompt: text,
    history: messages,
    memories
  });

  hideFootsteps();
  const replyText = result.ok ? result.reply : `Setup note: ${result.error}`;
  messages.push({ role: 'assistant', content: replyText });
  localStorage.setItem('bip_desktop_messages', JSON.stringify(messages));
  renderMessages();

  if (speakReply && 'speechSynthesis' in window) {
    window.speechSynthesis.cancel();
    const utter = new SpeechSynthesisUtterance(replyText.slice(0, 600));
    utter.onstart = () => { orbPhase = 'SPEAKING'; orbStatus.textContent = 'Speaking · Tap orb to stop'; };
    utter.onend = () => { orbPhase = 'IDLE'; orbStatus.textContent = 'Ready · Ctrl+Shift+B anytime'; };
    window.speechSynthesis.speak(utter);
  } else {
    orbPhase = 'IDLE';
    orbStatus.textContent = 'Ready · Ctrl+Shift+B anytime';
  }
}

let recognition = null;
function startListening() {
  if ('speechSynthesis' in window) window.speechSynthesis.cancel();
  const SpeechRec = window.SpeechRecognition || window.webkitSpeechRecognition;
  if (!SpeechRec) {
    orbStatus.textContent = 'SpeechRecognition not supported in this runtime; type below.';
    return;
  }
  recognition = new SpeechRec();
  recognition.lang = 'en-US';
  recognition.interimResults = true;
  orbPhase = 'LISTENING';
  orbStatus.textContent = 'Listening...';
  recognition.onresult = (event) => {
    const last = event.results[event.results.length - 1];
    const transcript = last[0].transcript;
    orbStatus.textContent = `"${transcript}"`;
    if (last.isFinal) {
      handlePrompt(transcript, true);
    }
  };
  recognition.onerror = () => {
    orbPhase = 'IDLE';
    orbStatus.textContent = 'Ready · Ctrl+Shift+B anytime';
  };
  recognition.start();
}

sendBtn.onclick = () => {
  const val = promptInput.value;
  promptInput.value = '';
  handlePrompt(val, false);
};

promptInput.addEventListener('keydown', (e) => {
  if (e.key === 'Enter' && !e.shiftKey) {
    e.preventDefault();
    sendBtn.click();
  }
});

micBtn.onclick = startListening;
orbCanvas.onclick = () => {
  if (orbPhase === 'SPEAKING') {
    window.speechSynthesis.cancel();
  }
  startListening();
};
stopVoiceBtn.onclick = () => {
  if ('speechSynthesis' in window) window.speechSynthesis.cancel();
  if (recognition) recognition.stop();
  orbPhase = 'IDLE';
  orbStatus.textContent = 'Ready · Ctrl+Shift+B anytime';
};

newChatBtn.onclick = () => {
  messages = [];
  localStorage.setItem('bip_desktop_messages', '[]');
  renderMessages();
};

addMemoryBtn.onclick = () => {
  const val = memoryInput.value.trim();
  if (!val) return;
  memories.push(val);
  memoryInput.value = '';
  localStorage.setItem('bip_desktop_memories', JSON.stringify(memories));
  renderMemories();
};

confirmActionBtn.onclick = async () => {
  if (!pendingAction) return;
  const act = pendingAction;
  pendingAction = null;
  confirmCard.classList.add('hidden');
  const res = await window.bipDesktop.executeAction(act);
  messages.push({ role: 'assistant', content: res.message });
  localStorage.setItem('bip_desktop_messages', JSON.stringify(messages));
  renderMessages();
};

cancelActionBtn.onclick = () => {
  pendingAction = null;
  confirmCard.classList.add('hidden');
};

window.bipDesktop.onSummoned(() => {
  promptInput.focus();
});

async function refreshTelemetry() {
  const t = await window.bipDesktop.getTelemetry();
  const bat = t.battery && t.battery.percent != null
    ? `Battery: ${t.battery.percent}%${t.battery.charging ? ' (Charging)' : ''}`
    : 'Power: Desktop AC / Telemetry';
  telemetryText.textContent = `${t.hostname} (${t.platform})\nRAM Free: ${t.freeMemGb} / ${t.totalMemGb} GB · ${t.cpus} CPUs\n${bat}`;
}

function animateCanvas(now) {
  // Draw Plasma Orb
  const w = orbCanvas.width;
  const h = orbCanvas.height;
  const cx = w / 2;
  const cy = h / 2;
  orbCtx.clearRect(0, 0, w, h);

  const speed = orbPhase === 'THINKING' ? 0.004 : orbPhase === 'LISTENING' ? 0.0028 : 0.0012;
  const angle = now * speed;
  const pulse = 1 + 0.06 * Math.sin(now * 0.003);
  const r = 56 * pulse;

  const halo = orbCtx.createRadialGradient(cx, cy, r * 0.2, cx, cy, 102);
  halo.addColorStop(0, 'rgba(0, 217, 255, 0.35)');
  halo.addColorStop(0.55, 'rgba(124, 58, 237, 0.2)');
  halo.addColorStop(1, 'rgba(5, 5, 10, 0)');
  orbCtx.fillStyle = halo;
  orbCtx.beginPath();
  orbCtx.arc(cx, cy, 102, 0, Math.PI * 2);
  orbCtx.fill();

  orbCtx.strokeStyle = '#00d9ff';
  orbCtx.lineWidth = 4;
  orbCtx.beginPath();
  orbCtx.arc(cx, cy, r * 1.24, angle, angle + Math.PI * 1.15);
  orbCtx.stroke();

  orbCtx.strokeStyle = '#7c3aed';
  orbCtx.lineWidth = 3;
  orbCtx.beginPath();
  orbCtx.arc(cx, cy, r * 1.1, -angle * 1.3, -angle * 1.3 + Math.PI * 0.9);
  orbCtx.stroke();

  const core = orbCtx.createRadialGradient(cx - 14, cy - 14, 6, cx, cy, r);
  core.addColorStop(0, '#ffffff');
  core.addColorStop(0.45, '#00d9ff');
  core.addColorStop(0.85, '#7c3aed');
  core.addColorStop(1, '#05050a');
  orbCtx.fillStyle = core;
  orbCtx.beginPath();
  orbCtx.arc(cx, cy, r, 0, Math.PI * 2);
  orbCtx.fill();

  // Draw Walking Typing Footsteps
  const fw = footstepsCanvas.width;
  const fh = footstepsCanvas.height;
  footCtx.clearRect(0, 0, fw, fh);
  const stride = ((now - stepStartTime) / 260) % 6;
  const spacing = fw / 6.6;
  for (let i = 0; i < 6; i++) {
    const isRight = i % 2 === 1;
    const x = spacing * (i + 0.7);
    const y = fh / 2 + (isRight ? 4.5 : -4.5);
    const dist = (stride - i + 6) % 6;
    const alpha = dist < 0.8 ? 1 : Math.max(0.14, 1 - (dist - 0.8) / 3);
    footCtx.fillStyle = isRight
      ? `rgba(0, 217, 255, ${alpha})`
      : `rgba(124, 58, 237, ${alpha})`;
    footCtx.beginPath();
    footCtx.ellipse(x, y, 4.5, 2.8, 0, 0, Math.PI * 2);
    footCtx.fill();
  }

  requestAnimationFrame(animateCanvas);
}

renderMessages();
renderMemories();
refreshTelemetry();
requestAnimationFrame(animateCanvas);
