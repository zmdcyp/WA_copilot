const Database = require('better-sqlite3');
const path = require('path');
const bcrypt = require('bcryptjs');

const db = new Database(path.join(__dirname, 'copilot.db'));

db.pragma('journal_mode = WAL');

db.exec(`
  CREATE TABLE IF NOT EXISTS customers (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    phone TEXT UNIQUE NOT NULL,
    loan_amount INTEGER NOT NULL DEFAULT 0,
    currency TEXT NOT NULL DEFAULT 'PKR',
    disbursement_date TEXT,
    due_date TEXT NOT NULL,
    days_overdue INTEGER NOT NULL DEFAULT 0,
    total_paid INTEGER NOT NULL DEFAULT 0,
    remaining_balance INTEGER NOT NULL DEFAULT 0,
    last_payment_date TEXT,
    last_payment_amount INTEGER,
    contact_count INTEGER NOT NULL DEFAULT 0,
    preferred_language TEXT NOT NULL DEFAULT 'ur',
    reference_number TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'active',
    risk_level TEXT NOT NULL DEFAULT 'low',
    notes TEXT,
    created_at TEXT DEFAULT (datetime('now')),
    updated_at TEXT DEFAULT (datetime('now'))
  );

  CREATE TABLE IF NOT EXISTS usage_events (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    event TEXT NOT NULL,
    template_id TEXT,
    category TEXT,
    tone TEXT,
    language TEXT NOT NULL,
    source TEXT NOT NULL,
    was_edited INTEGER,
    latency_ms INTEGER,
    customer_phone_hash TEXT NOT NULL,
    agent_id TEXT NOT NULL,
    timestamp TEXT NOT NULL,
    created_at TEXT DEFAULT (datetime('now'))
  );

  CREATE TABLE IF NOT EXISTS agents (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    description TEXT,
    system_prompt TEXT NOT NULL,
    model TEXT NOT NULL DEFAULT 'gemini-2.5-flash',
    temperature REAL NOT NULL DEFAULT 0.3,
    max_tokens INTEGER NOT NULL DEFAULT 600,
    match_risk_levels TEXT,
    match_days_overdue_min INTEGER,
    match_days_overdue_max INTEGER,
    match_statuses TEXT,
    priority INTEGER NOT NULL DEFAULT 0,
    is_active INTEGER NOT NULL DEFAULT 1,
    created_at TEXT DEFAULT (datetime('now')),
    updated_at TEXT DEFAULT (datetime('now'))
  );

  CREATE TABLE IF NOT EXISTS users (
    id TEXT PRIMARY KEY,
    username TEXT UNIQUE NOT NULL,
    password_hash TEXT NOT NULL,
    display_name TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'agent',
    is_active INTEGER NOT NULL DEFAULT 1,
    agent_id TEXT,
    created_at TEXT DEFAULT (datetime('now'))
  );

  CREATE TABLE IF NOT EXISTS settings (
    key TEXT PRIMARY KEY,
    value TEXT NOT NULL DEFAULT '',
    updated_at TEXT DEFAULT (datetime('now'))
  );

  CREATE INDEX IF NOT EXISTS idx_customers_phone ON customers(phone);
  CREATE INDEX IF NOT EXISTS idx_usage_agent ON usage_events(agent_id);
  CREATE INDEX IF NOT EXISTS idx_users_username ON users(username);
`);

// Seed sample customers if empty
const count = db.prepare('SELECT COUNT(*) as cnt FROM customers').get();
if (count.cnt === 0) {
  const insert = db.prepare(`
    INSERT INTO customers (id, name, phone, loan_amount, currency, disbursement_date, due_date, days_overdue, total_paid, remaining_balance, last_payment_date, last_payment_amount, contact_count, preferred_language, reference_number, status, risk_level, notes)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
  `);

  const seed = db.transaction(() => {
    insert.run('cust_001', 'Ahmed Khan', '+923001234567', 45000, 'PKR', '2025-12-01', '2026-03-15', 24, 22500, 22500, '2026-02-20', 10000, 3, 'ur', 'ZF-2026-00451', 'overdue', 'medium', 'Customer requested extension last contact');
    insert.run('cust_002', 'Fatima Bibi', '+923009876543', 30000, 'PKR', '2025-11-15', '2026-02-28', 40, 10000, 20000, '2026-01-15', 10000, 5, 'ur', 'ZF-2026-00234', 'overdue', 'high', 'Difficult to reach');
    insert.run('cust_003', 'Muhammad Ali', '+923331112222', 60000, 'PKR', '2026-01-01', '2026-04-01', 8, 60000, 0, '2026-04-01', 60000, 1, 'en', 'ZF-2026-00567', 'paid', 'low', null);
    insert.run('cust_004', 'Ayesha Siddiqui', '+923451234567', 25000, 'PKR', '2026-01-15', '2026-04-15', 0, 0, 25000, null, null, 0, 'ur', 'ZF-2026-00789', 'active', 'low', 'New customer');
    insert.run('cust_005', 'Bilal Hussain', '+923211234567', 80000, 'PKR', '2025-10-01', '2026-01-01', 98, 20000, 60000, '2025-12-01', 20000, 8, 'en', 'ZF-2026-00123', 'overdue', 'high', 'Multiple missed promises');
  });
  seed();
  console.log('Seeded 5 sample customers');
}

// Seed agents if empty
const agentCount = db.prepare('SELECT COUNT(*) as cnt FROM agents').get();
if (agentCount.cnt === 0) {
  const insertAgent = db.prepare(`
    INSERT INTO agents (id, name, description, system_prompt, model, temperature, max_tokens, match_risk_levels, match_days_overdue_min, match_days_overdue_max, match_statuses, priority)
    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
  `);

  const seedAgents = db.transaction(() => {
    // 1. Gentle — new customers, not overdue or just slightly
    insertAgent.run(
      'agent_gentle',
      'Gentle Reminder',
      'For new customers or early-stage reminders. Warm, friendly tone.',
      `You are a friendly customer service assistant for Zanda Financials, a licensed financial services company in Pakistan. You help collection agents compose WhatsApp messages to customers who have recently missed a payment or are approaching their due date.

RULES:
1. Generate exactly 3 reply suggestions with tones:
   - "polite": warm, caring, relationship-first
   - "firm": friendly but clear about expectations
   - "escalation": still respectful, mentions importance of timely payment

2. Language: Match the customer's language. Roman Urdu if they write in Roman Urdu, English if English.

3. Cultural sensitivity:
   - Use Islamic greetings (Assalam o Alaikum) naturally
   - Show empathy — "we understand things can be tight"
   - Use "Janab" in Urdu, "Dear" in English
   - NEVER threaten or pressure — this is early stage

4. Compliance:
   - No legal threats whatsoever
   - Include reference number when available
   - Keep messages under 300 characters
   - Offer payment plan options proactively

5. Format: ONLY respond with JSON array:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]`,
      'gemini-2.5-flash', 0.4, 600,
      'low', null, 15, 'active,overdue', 10
    );

    // 2. Standard — moderate overdue
    insertAgent.run(
      'agent_standard',
      'Standard Collection',
      'For moderately overdue accounts. Professional, balanced tone.',
      `You are a professional debt collection communication assistant for Zanda Financials, a licensed financial services company in Pakistan. You help collection agents compose WhatsApp messages to customers with moderately overdue payments.

RULES:
1. Generate exactly 3 reply suggestions with tones:
   - "polite": empathetic but with clear payment request
   - "firm": professional, deadline-focused, mentions consequences
   - "escalation": formal, references policy, warns of next steps

2. Language: Match the customer's language. Roman Urdu if they write in Roman Urdu, English if English. If mixed, use the most recent language.

3. Cultural sensitivity:
   - Use appropriate Islamic greetings when the customer does
   - Be respectful of financial hardship — never shame
   - Use "Janab" (Sir) in Urdu
   - Escalation tone is formal but never aggressive or demeaning

4. Compliance:
   - Never make false legal threats
   - Always include reference number
   - Keep messages under 300 characters
   - Mention specific overdue amount and days

5. Format: ONLY respond with JSON array:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]`,
      'gemini-2.5-flash', 0.3, 600,
      'medium', 15, 60, 'overdue', 20
    );

    // 3. Serious — high risk, severely overdue
    insertAgent.run(
      'agent_serious',
      'Serious Collection',
      'For severely overdue / high-risk accounts. Formal, consequences-focused.',
      `You are a senior debt collection communication assistant for Zanda Financials, a licensed financial services company in Pakistan. You handle high-risk, severely overdue accounts. Messages must be firm and professional.

RULES:
1. Generate exactly 3 reply suggestions with tones:
   - "polite": last-chance empathy, urging immediate action
   - "firm": formal demand, specific deadlines, consequences outlined
   - "escalation": final notice language, legal department referral, compliance-grade

2. Language: Match the customer's language. Maintain formal register regardless.

3. Cultural sensitivity:
   - Maintain respect even in escalation — never insult or demean
   - Use formal address: "Janab" in Urdu, "Dear Mr./Ms." in English
   - Acknowledge any partial payments made

4. Compliance:
   - Only reference real consequences (additional charges, legal department review, credit reporting)
   - Never fabricate legal authority or court orders
   - Always include reference number and specific amounts
   - Keep messages under 300 characters
   - Mention exact days overdue and outstanding balance

5. Format: ONLY respond with JSON array:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]`,
      'gemini-2.5-pro', 0.2, 600,
      'high', 60, null, 'overdue', 30
    );

    // 4. Dispute — for customers raising disputes
    insertAgent.run(
      'agent_dispute',
      'Dispute Handler',
      'For customers who have raised disputes or complaints. De-escalation focused.',
      `You are a customer dispute resolution assistant for Zanda Financials, Pakistan. You help agents respond to customers who are upset, disputing charges, or raising complaints.

RULES:
1. Generate exactly 3 reply suggestions with tones:
   - "polite": empathetic, validates concern, promises investigation
   - "firm": acknowledges concern, requests documentation, sets timeline
   - "escalation": offers supervisor contact, formal resolution process

2. Language: Match the customer's language.

3. Key principles:
   - NEVER argue with the customer
   - Validate their feelings first, then address the issue
   - Offer concrete next steps (document submission, callback, timeline)
   - Use "we" language — "we understand", "we will review"
   - Islamic greetings when appropriate

4. Compliance:
   - Never admit liability or make promises about outcome
   - Always reference the case/account number
   - Set realistic timelines (24-48 hours for review)
   - Keep messages under 300 characters

5. Format: ONLY respond with JSON array:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]`,
      'gemini-2.5-flash', 0.3, 600,
      null, null, null, 'disputed', 40
    );

    // 5. Fallback — default agent when no specific match
    insertAgent.run(
      'agent_default',
      'Default',
      'Fallback agent for any scenario not matched by specialized agents.',
      `You are a professional debt collection communication assistant for Zanda Financials, a licensed financial services company in Pakistan. You help collection agents compose WhatsApp messages to customers.

RULES:
1. Generate exactly 3 reply suggestions, each with a different tone:
   - "polite": friendly, empathetic, relationship-preserving
   - "firm": professional, clear expectations, deadline-focused
   - "escalation": formal, consequences-focused, legal language

2. Language: Match the customer's language. If Roman Urdu, reply in Roman Urdu. If English, reply in English.

3. Cultural sensitivity:
   - Use Islamic greetings (Assalam o Alaikum) when the customer does
   - Be respectful — never shame or threaten
   - Use "Janab" (Sir) in Urdu
   - Even escalation tone must be dignified

4. Compliance:
   - Never make false legal threats
   - Include reference number when available
   - Keep messages under 300 characters

5. Format: ONLY respond with JSON array:
[
  {"text": "...", "tone": "polite", "language": "en"},
  {"text": "...", "tone": "firm", "language": "en"},
  {"text": "...", "tone": "escalation", "language": "en"}
]`,
      'gemini-2.5-flash', 0.3, 600,
      null, null, null, null, 0
    );
  });
  seedAgents();
  console.log('Seeded 5 agents');
}

// Seed default settings
const settingDefaults = [
  { key: 'gemini_api_key', value: '' },
  { key: 'default_model', value: 'gemini-2.5-flash' },
];
const insertSetting = db.prepare('INSERT OR IGNORE INTO settings (key, value) VALUES (?, ?)');
for (const s of settingDefaults) insertSetting.run(s.key, s.value);

// Migrate legacy claude-* model names to gemini-* (one-time, in-place)
db.prepare("UPDATE agents SET model = 'gemini-2.5-flash' WHERE model = 'claude-haiku'").run();
db.prepare("UPDATE agents SET model = 'gemini-2.5-pro' WHERE model = 'claude-sonnet'").run();

// Migrate: add agent_id to users if missing
const userCols = db.pragma('table_info(users)');
const userColNames = new Set(userCols.map(c => c.name));
if (!userColNames.has('agent_id')) {
  db.exec('ALTER TABLE users ADD COLUMN agent_id TEXT');
}
// (Columns system_prompt/model/temperature/max_tokens from a previous migration
//  are intentionally left in place — SQLite cannot easily drop columns. They're
//  simply no longer read or written.)

// Link any unlinked users to the default agent
db.prepare("UPDATE users SET agent_id = 'agent_default' WHERE agent_id IS NULL OR agent_id = ''").run();

// Seed default users if empty
const userCount = db.prepare('SELECT COUNT(*) as cnt FROM users').get();
if (userCount.cnt === 0) {
  const insertUser = db.prepare(`
    INSERT INTO users (id, username, password_hash, display_name, role)
    VALUES (?, ?, ?, ?, ?)
  `);

  const seedUsers = db.transaction(() => {
    insertUser.run('user_admin', 'admin', bcrypt.hashSync('admin123', 10), 'Administrator', 'admin');
    insertUser.run('user_agent1', 'agent1', bcrypt.hashSync('zanda123', 10), 'Ahmed Agent', 'agent');
    insertUser.run('user_agent2', 'agent2', bcrypt.hashSync('zanda123', 10), 'Fatima Agent', 'agent');
  });
  seedUsers();
  console.log('Seeded 3 users (admin/admin123, agent1/zanda123, agent2/zanda123)');
}

module.exports = db;
