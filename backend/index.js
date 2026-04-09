require('dotenv').config();
const express = require('express');
const path = require('path');
const cors = require('cors');
const jwt = require('jsonwebtoken');
const bcrypt = require('bcryptjs');
const db = require('./db');

const app = express();
app.use(cors());
app.use(express.json({ limit: '1mb' }));
app.use('/admin', (req, res, next) => {
  res.setHeader('Cache-Control', 'no-cache, no-store, must-revalidate');
  res.setHeader('Pragma', 'no-cache');
  res.setHeader('Expires', '0');
  next();
}, express.static(path.join(__dirname, 'public')));

const PORT = process.env.PORT || 3900;
const JWT_SECRET = process.env.JWT_SECRET || 'copilot-jwt-secret-change-me';

// --- Settings helpers (DB-backed) ---
function getSetting(key, fallback = '') {
  const row = db.prepare('SELECT value FROM settings WHERE key = ?').get(key);
  return row?.value ?? fallback;
}

function setSetting(key, value) {
  db.prepare(`
    INSERT INTO settings (key, value, updated_at) VALUES (?, ?, datetime('now'))
    ON CONFLICT(key) DO UPDATE SET value = excluded.value, updated_at = datetime('now')
  `).run(key, value);
}

// --- Auth middleware ---
function auth(req, res, next) {
  const token = req.headers.authorization?.replace('Bearer ', '');
  if (!token) {
    return res.status(401).json({ error: 'unauthorized', message: 'No token provided' });
  }
  try {
    const payload = jwt.verify(token, JWT_SECRET);
    const user = db.prepare('SELECT * FROM users WHERE id = ? AND is_active = 1').get(payload.userId);
    if (!user) {
      return res.status(401).json({ error: 'unauthorized', message: 'User not found or disabled' });
    }
    req.user = {
      id: user.id,
      username: user.username,
      displayName: user.display_name,
      role: user.role,
      agentId: user.agent_id,
    };
    next();
  } catch {
    return res.status(401).json({ error: 'unauthorized', message: 'Invalid or expired token' });
  }
}

// --- Admin-only middleware ---
function requireAdmin(req, res, next) {
  if (req.user?.role !== 'admin') {
    return res.status(403).json({ error: 'forbidden', message: 'Admin role required' });
  }
  next();
}

// --- Gemini REST API helper ---
// Returns { text, latencyMs } or throws with { status, message }
async function callGemini({ model, systemPrompt, userPrompt, temperature, maxTokens }) {
  const apiKey = getSetting('gemini_api_key', '');
  if (!apiKey) {
    const err = new Error('Gemini API key is not configured. Open /admin to set it.');
    err.status = 500;
    err.code = 'no_api_key';
    throw err;
  }

  const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(apiKey)}`;
  const body = {
    systemInstruction: { parts: [{ text: systemPrompt }] },
    contents: [{ role: 'user', parts: [{ text: userPrompt }] }],
    generationConfig: {
      temperature: temperature ?? 0.3,
      maxOutputTokens: maxTokens ?? 1024,
      responseMimeType: 'application/json',
      // Disable "thinking" on Gemini 2.5 models — it silently eats maxOutputTokens
      // before any visible text is generated, which truncates short replies.
      // 0 = no thinking, direct generation (much faster + usable with small token budgets).
      thinkingConfig: { thinkingBudget: 0 },
    },
  };

  const startTime = Date.now();
  let response;
  try {
    response = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
  } catch (e) {
    const err = new Error(`Network error calling Gemini: ${e.message}`);
    err.status = 502;
    throw err;
  }

  const latencyMs = Date.now() - startTime;
  const json = await response.json().catch(() => ({}));

  if (!response.ok) {
    const message = json?.error?.message || `HTTP ${response.status}`;
    const err = new Error(message);
    err.status = response.status;
    err.code = json?.error?.status || 'gemini_error';
    throw err;
  }

  const text = json?.candidates?.[0]?.content?.parts?.map(p => p.text).join('') || '';
  return { text, latencyMs };
}


// --- Agent matching ---
function selectAgent(customer) {
  const agents = db.prepare(
    'SELECT * FROM agents WHERE is_active = 1 ORDER BY priority DESC'
  ).all();

  for (const agent of agents) {
    let matches = true;

    // Match risk level
    if (agent.match_risk_levels) {
      const levels = agent.match_risk_levels.split(',');
      if (!levels.includes(customer?.risk_level)) matches = false;
    }

    // Match days overdue range
    const days = customer?.days_overdue ?? 0;
    if (agent.match_days_overdue_min != null && days < agent.match_days_overdue_min) matches = false;
    if (agent.match_days_overdue_max != null && days > agent.match_days_overdue_max) matches = false;

    // Match status
    if (agent.match_statuses) {
      const statuses = agent.match_statuses.split(',');
      if (!statuses.includes(customer?.status)) matches = false;
    }

    if (matches) return agent;
  }

  // Fallback to default (priority 0, no match conditions)
  return agents[agents.length - 1] || null;
}

function buildUserPrompt(customer, messages, agentName) {
  const formattedMessages = messages
    .map(m => `${m.sender}: ${m.text}`)
    .join('\n');

  let customerProfile;
  if (customer) {
    customerProfile = `CUSTOMER PROFILE:
- Name: ${customer.name}
- Loan Amount: ₨${customer.loan_amount?.toLocaleString()}
- Due Date: ${customer.due_date}
- Days Overdue: ${customer.days_overdue}
- Total Paid: ₨${customer.total_paid?.toLocaleString()}
- Remaining Balance: ₨${customer.remaining_balance?.toLocaleString()}
- Previous Contacts: ${customer.contact_count}
- Preferred Language: ${customer.preferred_language}
- Reference: ${customer.reference_number}
- Status: ${customer.status}
- Risk Level: ${customer.risk_level}${customer.notes ? '\n- Notes: ' + customer.notes : ''}`;
  } else {
    customerProfile = 'CUSTOMER PROFILE: Not available.';
  }

  return `${customerProfile}

AGENT: ${agentName}

RECENT CONVERSATION:
${formattedMessages}

Generate 3 reply suggestions for the agent to send next.`;
}

// --- Health ---
app.get('/api/v1/health', (req, res) => {
  res.json({ status: 'ok', time: new Date().toISOString() });
});

// --- Login ---
app.post('/api/v1/auth/login', (req, res) => {
  const { username, password } = req.body;
  if (!username || !password) {
    return res.status(400).json({ error: 'bad_request', message: 'username and password required' });
  }

  const user = db.prepare('SELECT * FROM users WHERE username = ? AND is_active = 1').get(username);
  if (!user || !bcrypt.compareSync(password, user.password_hash)) {
    return res.status(401).json({ error: 'unauthorized', message: 'Invalid username or password' });
  }

  const token = jwt.sign({ userId: user.id, role: user.role }, JWT_SECRET, { expiresIn: '30d' });
  res.json({
    token,
    user: { id: user.id, username: user.username, display_name: user.display_name, role: user.role }
  });
});

// --- Customer ---
app.get('/api/v1/customer/:phone', auth, (req, res) => {
  const phone = req.params.phone;
  const customer = db.prepare('SELECT * FROM customers WHERE phone = ?').get(phone)
    || db.prepare('SELECT * FROM customers WHERE phone = ? OR phone = ?')
        .get(phone.replace('+', ''), '+' + phone.replace('+', ''));

  if (!customer) {
    return res.status(404).json({ error: 'customer_not_found', message: 'No customer found with this phone number' });
  }
  res.json(formatCustomer(customer));
});

app.get('/api/v1/customers', auth, (req, res) => {
  const customers = db.prepare('SELECT * FROM customers ORDER BY name').all();
  res.json(customers.map(formatCustomer));
});

app.post('/api/v1/customer', auth, (req, res) => {
  const c = req.body;
  if (!c.name || !c.phone || !c.reference_number) {
    return res.status(400).json({ error: 'bad_request', message: 'name, phone, reference_number required' });
  }
  const id = c.id || 'cust_' + Date.now();
  db.prepare(`
    INSERT OR REPLACE INTO customers (id, name, phone, loan_amount, currency, disbursement_date, due_date, days_overdue, total_paid, remaining_balance, last_payment_date, last_payment_amount, contact_count, preferred_language, reference_number, status, risk_level, notes, updated_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, datetime('now'))
  `).run(id, c.name, c.phone, c.loan_amount||0, c.currency||'PKR', c.disbursement_date||null, c.due_date||'', c.days_overdue||0, c.total_paid||0, c.remaining_balance||0, c.last_payment_date||null, c.last_payment_amount||null, c.contact_count||0, c.preferred_language||'ur', c.reference_number, c.status||'active', c.risk_level||'low', c.notes||null);
  res.status(201).json({ ok: true, id });
});

// --- AI Generate Reply (new: server-side prompt + agent selection) ---
app.post('/api/v1/ai/generate-reply', auth, async (req, res) => {
  const { contact_name, phone, messages, agent_name, agent_id: agentIdOverride, model: modelOverride } = req.body;

  if (!messages || messages.length === 0) {
    return res.status(400).json({ error: 'bad_request', message: 'messages required' });
  }

  // 1. Look up customer context
  let customer = null;
  if (phone) {
    customer = db.prepare('SELECT * FROM customers WHERE phone = ?').get(phone)
      || db.prepare('SELECT * FROM customers WHERE phone = ? OR phone = ?')
          .get(phone.replace('+', ''), '+' + phone.replace('+', ''));
  }

  // 2. Select agent (auto or override)
  let agent;
  if (agentIdOverride) {
    agent = db.prepare('SELECT * FROM agents WHERE id = ? AND is_active = 1').get(agentIdOverride);
  }
  if (!agent) {
    agent = selectAgent(customer);
  }
  if (!agent) {
    return res.status(500).json({ error: 'no_agent', message: 'No active agent available' });
  }

  // 3. Build prompt
  const userPrompt = buildUserPrompt(
    customer ? formatCustomer(customer) : null,
    messages,
    agent_name || 'Agent'
  );

  // 4. Call Gemini
  const modelId = modelOverride || agent.model || getSetting('default_model', 'gemini-2.5-flash');

  try {
    const { text: rawText, latencyMs } = await callGemini({
      model: modelId,
      systemPrompt: agent.system_prompt,
      userPrompt,
      temperature: agent.temperature,
      maxTokens: agent.max_tokens,
    });
    const suggestions = parseAiResponse(rawText);

    res.json({
      suggestions,
      agent_used: { id: agent.id, name: agent.name },
      model_used: modelId,
      latency_ms: latencyMs,
      customer_found: !!customer,
    });
  } catch (err) {
    console.error('Gemini API error (generate-reply):', err.message);
    if (err.status === 429) {
      return res.status(429).json({ error: 'rate_limited', retry_after_ms: 5000 });
    }
    res.status(err.status || 500).json({ error: err.code || 'llm_error', message: err.message });
  }
});


// --- AI Analyze Clipboard (clipboard-driven co-pilot) ---
// Uses the AI agent linked to the authenticated user.
app.post('/api/v1/ai/analyze-clipboard', auth, async (req, res) => {
  const { text } = req.body;
  if (!text || typeof text !== 'string' || text.trim().length === 0) {
    return res.status(400).json({ error: 'bad_request', message: 'text required' });
  }

  // Resolve the agent linked to this user; fall back to agent_default
  let agent = null;
  if (req.user.agentId) {
    agent = db.prepare('SELECT * FROM agents WHERE id = ? AND is_active = 1').get(req.user.agentId);
  }
  if (!agent) {
    agent = db.prepare("SELECT * FROM agents WHERE id = 'agent_default' AND is_active = 1").get()
      || db.prepare('SELECT * FROM agents WHERE is_active = 1 ORDER BY priority DESC LIMIT 1').get();
  }
  if (!agent) {
    return res.status(500).json({
      error: 'no_agent',
      message: 'No AI agent linked to this user and no default available. Please set one in /admin.',
    });
  }

  const userPrompt = `CUSTOMER MESSAGE (copied from clipboard):
${text.trim()}

EMPLOYEE: ${req.user.displayName || req.user.username}

Generate 3 reply suggestions for the employee to send next.`;

  const modelId = agent.model || getSetting('default_model', 'gemini-2.5-flash');

  try {
    const { text: rawText, latencyMs } = await callGemini({
      model: modelId,
      systemPrompt: agent.system_prompt,
      userPrompt,
      temperature: agent.temperature,
      maxTokens: agent.max_tokens,
    });
    const suggestions = parseAiResponse(rawText);

    res.json({
      suggestions,
      agent_used: { id: agent.id, name: agent.name },
      model_used: modelId,
      latency_ms: latencyMs,
    });
  } catch (err) {
    console.error('Gemini API error (analyze-clipboard):', err.message);
    if (err.status === 429) {
      return res.status(429).json({ error: 'rate_limited', retry_after_ms: 5000 });
    }
    res.status(err.status || 500).json({ error: err.code || 'llm_error', message: err.message });
  }
});


function parseAiResponse(rawText) {
  try {
    const cleaned = rawText.replace(/^```json\n?/, '').replace(/^```\n?/, '').replace(/\n?```$/, '').trim();
    return JSON.parse(cleaned);
  } catch {
    const match = rawText.match(/\[[\s\S]*\]/);
    if (match) return JSON.parse(match[0]);
    return [];
  }
}

// --- Agents CRUD ---
app.get('/api/v1/agents', auth, (req, res) => {
  const agents = db.prepare('SELECT * FROM agents ORDER BY priority DESC').all();
  res.json(agents.map(formatAgent));
});

// Agent match test — MUST be before /agents/:id
app.post('/api/v1/agents/match', auth, (req, res) => {
  const { phone, risk_level, days_overdue, status } = req.body;

  let customer = null;
  if (phone) {
    customer = db.prepare('SELECT * FROM customers WHERE phone = ?').get(phone)
      || db.prepare('SELECT * FROM customers WHERE phone = ? OR phone = ?')
          .get(phone.replace('+', ''), '+' + phone.replace('+', ''));
  }

  const mockCustomer = customer ? formatCustomer(customer) : {
    risk_level: risk_level || 'low',
    days_overdue: days_overdue || 0,
    status: status || 'active',
  };

  const agent = selectAgent(mockCustomer);
  res.json({
    matched_agent: agent ? { id: agent.id, name: agent.name, description: agent.description, model: agent.model } : null,
    customer_found: !!customer,
  });
});

app.get('/api/v1/agents/:id', auth, (req, res) => {
  const agent = db.prepare('SELECT * FROM agents WHERE id = ?').get(req.params.id);
  if (!agent) return res.status(404).json({ error: 'not_found' });
  res.json(formatAgent(agent));
});

app.post('/api/v1/agents', auth, (req, res) => {
  const a = req.body;
  if (!a.name || !a.system_prompt) {
    return res.status(400).json({ error: 'bad_request', message: 'name and system_prompt required' });
  }
  const id = a.id || 'agent_' + Date.now();
  db.prepare(`
    INSERT OR REPLACE INTO agents (id, name, description, system_prompt, model, temperature, max_tokens, match_risk_levels, match_days_overdue_min, match_days_overdue_max, match_statuses, priority, is_active, updated_at)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, datetime('now'))
  `).run(id, a.name, a.description||null, a.system_prompt, a.model||'claude-haiku', a.temperature??0.3, a.max_tokens||600, a.match_risk_levels||null, a.match_days_overdue_min??null, a.match_days_overdue_max??null, a.match_statuses||null, a.priority||0, a.is_active !== false ? 1 : 0);
  res.status(201).json({ ok: true, id });
});

app.delete('/api/v1/agents/:id', auth, (req, res) => {
  db.prepare('UPDATE agents SET is_active = 0, updated_at = datetime(\'now\') WHERE id = ?').run(req.params.id);
  res.json({ ok: true });
});


// --- Analytics ---
app.post('/api/v1/analytics/template-usage', auth, (req, res) => {
  const { event, template_id, category, tone, language, source, was_edited, latency_ms, customer_phone_hash, agent_id, timestamp } = req.body;
  if (!event || !language || !source || !customer_phone_hash || !agent_id || !timestamp) {
    return res.status(400).json({ error: 'bad_request', message: 'Missing required fields' });
  }
  db.prepare(`
    INSERT INTO usage_events (event, template_id, category, tone, language, source, was_edited, latency_ms, customer_phone_hash, agent_id, timestamp)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
  `).run(event, template_id||null, category||null, tone||null, language, source, was_edited?1:0, latency_ms||null, customer_phone_hash, agent_id, timestamp);
  res.status(201).json({ ok: true });
});

// --- Admin: Settings ---
// GET returns the full settings map, but masks the api key to the last 4 chars
app.get('/api/v1/admin/settings', auth, requireAdmin, (req, res) => {
  const rows = db.prepare('SELECT key, value, updated_at FROM settings').all();
  const out = {};
  for (const row of rows) {
    if (row.key === 'gemini_api_key') {
      const v = row.value || '';
      out[row.key] = {
        is_set: v.length > 0,
        preview: v.length > 4 ? '••••' + v.slice(-4) : '',
        updated_at: row.updated_at,
      };
    } else {
      out[row.key] = { value: row.value, updated_at: row.updated_at };
    }
  }
  res.json(out);
});

// PUT updates one or more settings. Empty string for gemini_api_key is ignored
// (use DELETE to clear). Body: { gemini_api_key?: string, default_model?: string }
app.put('/api/v1/admin/settings', auth, requireAdmin, (req, res) => {
  const { gemini_api_key, default_model } = req.body || {};
  if (typeof gemini_api_key === 'string' && gemini_api_key.trim().length > 0) {
    setSetting('gemini_api_key', gemini_api_key.trim());
  }
  if (typeof default_model === 'string' && default_model.trim().length > 0) {
    setSetting('default_model', default_model.trim());
  }
  res.json({ ok: true });
});

app.delete('/api/v1/admin/settings/gemini_api_key', auth, requireAdmin, (req, res) => {
  setSetting('gemini_api_key', '');
  res.json({ ok: true });
});

// Test the current Gemini key with a tiny probe request
app.post('/api/v1/admin/settings/test-gemini', auth, requireAdmin, async (req, res) => {
  const model = (req.body && req.body.model) || getSetting('default_model', 'gemini-2.5-flash');
  try {
    const { text, latencyMs } = await callGemini({
      model,
      systemPrompt: 'Respond with the single word OK.',
      userPrompt: 'ping',
      temperature: 0,
      maxTokens: 10,
    });
    res.json({ ok: true, model, latency_ms: latencyMs, reply: text.slice(0, 100) });
  } catch (err) {
    res.status(err.status || 500).json({ ok: false, error: err.code || 'error', message: err.message });
  }
});

// --- Admin: Agent edit (PUT replaces, more restful than the existing POST upsert) ---
app.put('/api/v1/admin/agents/:id', auth, requireAdmin, (req, res) => {
  const id = req.params.id;
  const existing = db.prepare('SELECT * FROM agents WHERE id = ?').get(id);
  if (!existing) return res.status(404).json({ error: 'not_found' });

  const a = req.body || {};
  db.prepare(`
    UPDATE agents SET
      name = ?, description = ?, system_prompt = ?, model = ?,
      temperature = ?, max_tokens = ?,
      match_risk_levels = ?, match_days_overdue_min = ?, match_days_overdue_max = ?, match_statuses = ?,
      priority = ?, is_active = ?, updated_at = datetime('now')
    WHERE id = ?
  `).run(
    a.name ?? existing.name,
    a.description ?? existing.description,
    a.system_prompt ?? existing.system_prompt,
    a.model ?? existing.model,
    a.temperature ?? existing.temperature,
    a.max_tokens ?? existing.max_tokens,
    a.match_risk_levels ?? existing.match_risk_levels,
    a.match_days_overdue_min ?? existing.match_days_overdue_min,
    a.match_days_overdue_max ?? existing.match_days_overdue_max,
    a.match_statuses ?? existing.match_statuses,
    a.priority ?? existing.priority,
    (a.is_active === undefined ? existing.is_active : (a.is_active ? 1 : 0)),
    id
  );
  res.json({ ok: true });
});

// --- Admin: Users (list + add + edit, each user linked to an agent) ---
app.get('/api/v1/admin/users', auth, requireAdmin, (req, res) => {
  const rows = db.prepare(`
    SELECT u.id, u.username, u.display_name, u.role, u.is_active, u.agent_id, u.created_at,
           a.name AS agent_name
    FROM users u LEFT JOIN agents a ON a.id = u.agent_id
    ORDER BY u.created_at
  `).all();
  res.json(rows.map(r => ({ ...r, is_active: !!r.is_active })));
});

app.post('/api/v1/admin/users', auth, requireAdmin, (req, res) => {
  const { username, password, display_name, role, agent_id } = req.body || {};
  if (!username || !password || !display_name) {
    return res.status(400).json({ error: 'bad_request', message: 'username, password, display_name required' });
  }
  const existing = db.prepare('SELECT id FROM users WHERE username = ?').get(username);
  if (existing) return res.status(409).json({ error: 'conflict', message: 'Username taken' });

  // Validate agent_id if given
  let resolvedAgentId = null;
  if (agent_id) {
    const agent = db.prepare('SELECT id FROM agents WHERE id = ?').get(agent_id);
    if (!agent) return res.status(400).json({ error: 'bad_request', message: 'Unknown agent_id' });
    resolvedAgentId = agent.id;
  }

  const id = 'user_' + Date.now();
  db.prepare(`
    INSERT INTO users (id, username, password_hash, display_name, role, agent_id)
    VALUES (?, ?, ?, ?, ?, ?)
  `).run(
    id, username, bcrypt.hashSync(password, 10), display_name,
    role === 'admin' ? 'admin' : 'agent',
    resolvedAgentId,
  );
  res.status(201).json({ ok: true, id });
});

app.put('/api/v1/admin/users/:id', auth, requireAdmin, (req, res) => {
  const id = req.params.id;
  const existing = db.prepare('SELECT * FROM users WHERE id = ?').get(id);
  if (!existing) return res.status(404).json({ error: 'not_found' });
  const { password, display_name, role, is_active, agent_id } = req.body || {};

  // Validate agent_id if provided (null clears it)
  let resolvedAgentId = existing.agent_id;
  if (agent_id !== undefined) {
    if (agent_id === null || agent_id === '') {
      resolvedAgentId = null;
    } else {
      const agent = db.prepare('SELECT id FROM agents WHERE id = ?').get(agent_id);
      if (!agent) return res.status(400).json({ error: 'bad_request', message: 'Unknown agent_id' });
      resolvedAgentId = agent.id;
    }
  }

  db.prepare(`
    UPDATE users SET
      password_hash = ?,
      display_name = ?,
      role = ?,
      is_active = ?,
      agent_id = ?
    WHERE id = ?
  `).run(
    password ? bcrypt.hashSync(password, 10) : existing.password_hash,
    display_name ?? existing.display_name,
    role ?? existing.role,
    (is_active === undefined ? existing.is_active : (is_active ? 1 : 0)),
    resolvedAgentId,
    id
  );
  res.json({ ok: true });
});

// --- Admin: Agents CRUD ---
app.get('/api/v1/admin/agents', auth, requireAdmin, (req, res) => {
  const rows = db.prepare('SELECT * FROM agents ORDER BY name').all();
  res.json(rows.map(formatAgent));
});

app.post('/api/v1/admin/agents', auth, requireAdmin, (req, res) => {
  const { name, description, system_prompt, model, temperature, max_tokens, is_active } = req.body || {};
  if (!name || !system_prompt) {
    return res.status(400).json({ error: 'bad_request', message: 'name and system_prompt required' });
  }
  const id = 'agent_' + Date.now();
  db.prepare(`
    INSERT INTO agents (id, name, description, system_prompt, model, temperature, max_tokens, priority, is_active)
    VALUES (?, ?, ?, ?, ?, ?, ?, 0, ?)
  `).run(
    id, name, description || null, system_prompt,
    model || 'gemini-2.5-flash',
    typeof temperature === 'number' ? temperature : 0.3,
    typeof max_tokens === 'number' ? max_tokens : 600,
    is_active === false ? 0 : 1,
  );
  res.status(201).json({ ok: true, id });
});

app.delete('/api/v1/admin/agents/:id', auth, requireAdmin, (req, res) => {
  const id = req.params.id;
  if (id === 'agent_default') {
    return res.status(400).json({ error: 'bad_request', message: 'Cannot delete the default agent' });
  }
  // Unlink any users first
  db.prepare('UPDATE users SET agent_id = NULL WHERE agent_id = ?').run(id);
  db.prepare('DELETE FROM agents WHERE id = ?').run(id);
  res.json({ ok: true });
});

// --- Helpers ---
function formatCustomer(row) {
  return {
    id: row.id, name: row.name, phone: row.phone,
    loan_amount: row.loan_amount, currency: row.currency,
    disbursement_date: row.disbursement_date, due_date: row.due_date,
    days_overdue: row.days_overdue, total_paid: row.total_paid,
    remaining_balance: row.remaining_balance,
    last_payment_date: row.last_payment_date, last_payment_amount: row.last_payment_amount,
    contact_count: row.contact_count, preferred_language: row.preferred_language,
    reference_number: row.reference_number,
    status: row.status, risk_level: row.risk_level, notes: row.notes,
  };
}

function formatAgent(row) {
  return {
    id: row.id, name: row.name, description: row.description,
    system_prompt: row.system_prompt, model: row.model,
    temperature: row.temperature, max_tokens: row.max_tokens,
    match_risk_levels: row.match_risk_levels, match_days_overdue_min: row.match_days_overdue_min,
    match_days_overdue_max: row.match_days_overdue_max, match_statuses: row.match_statuses,
    priority: row.priority, is_active: !!row.is_active,
  };
}

app.listen(PORT, () => {
  console.log(`WA Copilot backend running on http://localhost:${PORT}`);
});
