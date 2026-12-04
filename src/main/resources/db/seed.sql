-- Sample data for the demo. Every company and address here is fictional and uses
-- the reserved .example.com domain, so nothing can ever be delivered by accident.
-- Re-running is harmless: fixed UUIDs + ON CONFLICT DO NOTHING.

INSERT INTO campaigns (id, industry, lead_type) VALUES
  ('11111111-1111-4111-8111-111111111111', 'fintech', 'hiring_partner'),
  ('11111111-1111-4111-8111-222222222222', 'IT services', 'corporate_training')
ON CONFLICT (id) DO NOTHING;

INSERT INTO leads
  (id, campaign_id, company_name, domain, website, industry, location, summary, source_url, fit_score, fit_reasons, stage, enriched_at)
VALUES
  ('a0000000-0000-4000-8000-000000000001', '11111111-1111-4111-8111-111111111111',
   'Nimbus Labs', 'nimbuslabs.example.com', 'https://nimbuslabs.example.com', 'fintech', 'Bangalore',
   'Payments infrastructure startup building settlement rails for neobanks.',
   'https://nimbuslabs.example.com/careers', 75,
   '[{"points":25,"reason":"Matches the target industry"},{"points":25,"reason":"Public signs of active hiring"},{"points":15,"reason":"Relevant HR / talent contact found"},{"points":10,"reason":"Has a deliverable named-style email"}]',
   'new', now() - interval '2 days'),

  ('a0000000-0000-4000-8000-000000000002', '11111111-1111-4111-8111-111111111111',
   'LedgerLoop', 'ledgerloop.example.com', 'https://ledgerloop.example.com', 'fintech', 'Bangalore',
   'Accounting automation for mid-market finance teams.',
   'https://ledgerloop.example.com/about', 72,
   '[{"points":25,"reason":"Matches the target industry"},{"points":15,"reason":"Recent funding announcement (growth signal)"},{"points":15,"reason":"Relevant HR / talent contact found"},{"points":10,"reason":"Has a deliverable named-style email"},{"points":7,"reason":"Large-team profile fits training"}]',
   'contacted', now() - interval '3 days'),

  ('a0000000-0000-4000-8000-000000000003', '11111111-1111-4111-8111-111111111111',
   'PayVault', 'payvault.example.com', 'https://payvault.example.com', 'fintech', 'Bangalore',
   'Treasury and payouts platform for marketplaces.',
   'https://payvault.example.com/team', 61,
   '[{"points":25,"reason":"Matches the target industry"},{"points":25,"reason":"Public signs of active hiring"},{"points":4,"reason":"Only a generic inbox available"}]',
   'replied', now() - interval '5 days'),

  ('a0000000-0000-4000-8000-000000000004', '11111111-1111-4111-8111-111111111111',
   'ByteBank', 'bytebank.example.com', 'https://bytebank.example.com', 'fintech', 'Mumbai',
   'Digital banking stack for cooperative banks.',
   'https://bytebank.example.com/careers', 84,
   '[{"points":25,"reason":"Matches the target industry"},{"points":25,"reason":"Public signs of active hiring"},{"points":15,"reason":"Recent funding announcement (growth signal)"},{"points":10,"reason":"Reports team size, so volume is estimable"},{"points":15,"reason":"Relevant HR / talent contact found"}]',
   'meeting', now() - interval '9 days'),

  ('a0000000-0000-4000-8000-000000000005', '11111111-1111-4111-8111-111111111111',
   'SettleKit', 'settlekit.example.com', 'https://settlekit.example.com', 'fintech', 'Bangalore',
   'Reconciliation tooling for payment aggregators.',
   'https://settlekit.example.com/about', 44,
   '[{"points":25,"reason":"Matches the target industry"},{"points":15,"reason":"Recent funding announcement (growth signal)"},{"points":4,"reason":"Only a generic inbox available"}]',
   'lost', now() - interval '12 days'),

  ('a0000000-0000-4000-8000-000000000006', '11111111-1111-4111-8111-222222222222',
   'NorthBridge IT', 'northbridge.example.com', 'https://northbridge.example.com', 'IT services', 'Pune',
   'Managed cloud and QA services for global clients.',
   'https://northbridge.example.com/careers', NULL, '[]', 'new', NULL),

  ('a0000000-0000-4000-8000-000000000007', '11111111-1111-4111-8111-222222222222',
   'Kite College of Engineering', 'kitecollege.example.com', 'https://kitecollege.example.com', 'education', 'Hyderabad',
   'Engineering college with a 400-student placement cell.',
   'https://kitecollege.example.com/placement', NULL, '[]', 'new', NULL),

  ('a0000000-0000-4000-8000-000000000008', '11111111-1111-4111-8111-111111111111',
   'Quartz Pay', 'quartzpay.example.com', 'https://quartzpay.example.com', 'fintech', 'Bangalore',
   'Cross-border payroll for remote teams.',
   'https://quartzpay.example.com/contact', 58, '[]', 'suppressed', now() - interval '20 days')
ON CONFLICT (domain) DO NOTHING;

INSERT INTO contacts (id, lead_id, name, role, email, email_source_url, verify) VALUES
  ('c0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000001', 'Priya Nair', 'Talent Acquisition Lead',
   'priya.nair@nimbuslabs.example.com', 'https://nimbuslabs.example.com/careers', 'valid'),
  ('c0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000002', NULL, 'HR / Talent contact',
   'hr@ledgerloop.example.com', 'https://ledgerloop.example.com/contact', 'role_based'),
  ('c0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000003', NULL, NULL,
   'hello@payvault.example.com', 'https://payvault.example.com/contact', 'role_based'),
  ('c0000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000004', 'Arjun Mehta', 'Head of People',
   'arjun.mehta@bytebank.example.com', 'https://bytebank.example.com/about', 'valid'),
  ('c0000000-0000-4000-8000-000000000005', 'a0000000-0000-4000-8000-000000000005', NULL, NULL,
   'info@settlekit.example.com', 'https://settlekit.example.com/contact', 'role_based'),
  ('c0000000-0000-4000-8000-000000000006', 'a0000000-0000-4000-8000-000000000006', NULL, 'L&D Manager',
   'learning@northbridge.example.com', 'https://northbridge.example.com/careers', 'role_based'),
  ('c0000000-0000-4000-8000-000000000007', 'a0000000-0000-4000-8000-000000000007', NULL, 'Placement cell',
   'placement@kitecollege.example.com', 'https://kitecollege.example.com/placement', 'role_based'),
  ('c0000000-0000-4000-8000-000000000008', 'a0000000-0000-4000-8000-000000000008', NULL, NULL,
   'team@quartzpay.example.com', 'https://quartzpay.example.com/contact', 'role_based')
ON CONFLICT (lead_id, email) DO NOTHING;

INSERT INTO research_facts (id, lead_id, fact, source_url) VALUES
  ('f0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000001',
   'is actively hiring: "We''re hiring 40+ engineers across payments and risk for our Bangalore office."',
   'https://nimbuslabs.example.com/careers'),
  ('f0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000001',
   'recently launched a product or feature: "Introducing instant settlement for neobank partners."',
   'https://nimbuslabs.example.com/blog'),
  ('f0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000002',
   'recently announced funding: "LedgerLoop raised a Series B to expand its finance automation suite."',
   'https://ledgerloop.example.com/about'),
  ('f0000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000002',
   'is actively hiring: "Open roles in engineering, data and customer success."',
   'https://ledgerloop.example.com/careers'),
  ('f0000000-0000-4000-8000-000000000005', 'a0000000-0000-4000-8000-000000000003',
   'is actively hiring: "Join our team — we are growing the platform group."',
   'https://payvault.example.com/careers'),
  ('f0000000-0000-4000-8000-000000000006', 'a0000000-0000-4000-8000-000000000004',
   'reports team size on its site: "A team of 320 engineers and product specialists."',
   'https://bytebank.example.com/about'),
  ('f0000000-0000-4000-8000-000000000007', 'a0000000-0000-4000-8000-000000000004',
   'is actively hiring: "We are hiring across engineering and platform reliability."',
   'https://bytebank.example.com/careers'),
  ('f0000000-0000-4000-8000-000000000008', 'a0000000-0000-4000-8000-000000000005',
   'recently announced funding: "SettleKit closed a seed round led by fintech operators."',
   'https://settlekit.example.com/about'),
  ('f0000000-0000-4000-8000-000000000009', 'a0000000-0000-4000-8000-000000000006',
   'is actively hiring: "We are hiring 60 engineers for our Pune delivery centre."',
   'https://northbridge.example.com/careers'),
  ('f0000000-0000-4000-8000-00000000000a', 'a0000000-0000-4000-8000-000000000007',
   'reports team size on its site: "Placement cell supporting 400 final-year students."',
   'https://kitecollege.example.com/placement')
ON CONFLICT (lead_id, fact) DO NOTHING;

-- A sent first email + reply for PayVault (replied, interested).
INSERT INTO emails (id, lead_id, contact_id, step, version, subject, body, fact_id, status, gmail_message_id, gmail_thread_id, sent_at) VALUES
  ('e0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000003', 'c0000000-0000-4000-8000-000000000003',
   0, 'A', 'PayVault''s platform hiring', 'Hi there,

I saw that PayVault is growing the platform group. I work with engineering teams on structured upskilling, and I wondered whether a 15-minute call would be useful to see if there is a fit.

Happy to keep it short — would next week work?

— Your Name

If this isn''t relevant, you can opt out here and I won''t contact you again: https://outreachpilot.example.com/unsubscribe?e=hello%40payvault.example.com&s=demo',
   'f0000000-0000-4000-8000-000000000005', 'sent', 'seed-msg-1', 'seed-thread-1', now() - interval '6 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO replies (id, lead_id, gmail_message_id, snippet, classification, suggested_reply, received_at) VALUES
  ('b0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000003', 'seed-reply-1',
   'Thanks for reaching out — we are hiring and could use help with engineer upskilling. Can you share times next week?',
   'interested', 'Happy to. Would Tuesday or Thursday afternoon work for a 15-minute call?', now() - interval '4 days')
ON CONFLICT (gmail_message_id) DO NOTHING;

-- A sent first email + reply for ByteBank (meeting booked).
INSERT INTO emails (id, lead_id, contact_id, step, version, subject, body, fact_id, status, gmail_message_id, gmail_thread_id, sent_at) VALUES
  ('e0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000004', 'c0000000-0000-4000-8000-000000000004',
   0, 'B', 'A quick idea for ByteBank''s engineering team', 'Hi Arjun,

ByteBank reports a team of 320 engineers and product specialists. A question I often hear from teams at that scale is how to keep upskilling consistent across squads.

I run structured engineering programmes and would value a 15-minute conversation to see whether that is relevant for you. Would next week suit?

— Your Name

If this isn''t relevant, you can opt out here and I won''t contact you again: https://outreachpilot.example.com/unsubscribe?e=arjun.mehta%40bytebank.example.com&s=demo',
   'f0000000-0000-4000-8000-000000000006', 'sent', 'seed-msg-2', 'seed-thread-2', now() - interval '10 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO replies (id, lead_id, gmail_message_id, snippet, classification, suggested_reply, received_at) VALUES
  ('b0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000004', 'seed-reply-2',
   'This is interesting. Could we set up a call with our L&D lead next week?',
   'interested', 'Great — I will send a short agenda and two time options for next week.', now() - interval '8 days')
ON CONFLICT (gmail_message_id) DO NOTHING;

-- A sent first email for LedgerLoop still awaiting a reply, with a follow-up drafted.
INSERT INTO emails (id, lead_id, contact_id, step, version, subject, body, fact_id, status, gmail_message_id, gmail_thread_id, sent_at) VALUES
  ('e0000000-0000-4000-8000-000000000003', 'a0000000-0000-4000-8000-000000000002', 'c0000000-0000-4000-8000-000000000002',
   0, 'A', 'LedgerLoop hiring + upskilling', 'Hi,

LedgerLoop recently raised a Series B to expand its finance automation suite, and there are open roles across engineering and data.

I work on structured engineering upskilling and wanted to ask whether a 15-minute call would be useful. Happy to keep it short — would next week work?

— Your Name

If this isn''t relevant, you can opt out here and I won''t contact you again: https://outreachpilot.example.com/unsubscribe?e=hr%40ledgerloop.example.com&s=demo',
   'f0000000-0000-4000-8000-000000000003', 'sent', 'seed-msg-3', 'seed-thread-3', now() - interval '4 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO followups (id, lead_id, step, due_at, status) VALUES
  ('d0000000-0000-4000-8000-000000000001', 'a0000000-0000-4000-8000-000000000002', 1, now() + interval '2 days', 'pending'),
  ('d0000000-0000-4000-8000-000000000002', 'a0000000-0000-4000-8000-000000000002', 2, now() + interval '9 days', 'pending')
ON CONFLICT (lead_id, step) DO NOTHING;

-- A draft waiting in the review queue for Nimbus Labs.
INSERT INTO emails (id, lead_id, contact_id, step, version, subject, body, fact_id, status, created_at) VALUES
  ('e0000000-0000-4000-8000-000000000004', 'a0000000-0000-4000-8000-000000000001', 'c0000000-0000-4000-8000-000000000001',
   0, 'A', 'Nimbus Labs'' payments hiring',
   'Hi Priya,

I came across Nimbus Labs while looking at payments teams in Bangalore, and saw this: "We''re hiring 40+ engineers across payments and risk for our Bangalore office."

I run structured engineering upskilling programmes and wanted to ask whether a 15-minute call would be useful to see if there is a fit. Happy to keep it short — would next week work?

— Your Name

If this isn''t relevant, you can opt out here and I won''t contact you again: https://outreachpilot.example.com/unsubscribe?e=priya.nair%40nimbuslabs.example.com&s=demo',
   'f0000000-0000-4000-8000-000000000001', 'draft', now() - interval '1 day')
ON CONFLICT (id) DO NOTHING;

-- Event timeline for the demo leads.
INSERT INTO events (lead_id, type, payload, created_at) VALUES
  ('a0000000-0000-4000-8000-000000000001', 'lead_found', '{"source":"https://nimbuslabs.example.com/careers"}', now() - interval '2 days'),
  ('a0000000-0000-4000-8000-000000000001', 'enriched', '{"emailsAdded":1,"factsAdded":2}', now() - interval '2 days'),
  ('a0000000-0000-4000-8000-000000000001', 'scored', '{"score":75}', now() - interval '2 days'),
  ('a0000000-0000-4000-8000-000000000001', 'drafted', '{"step":0}', now() - interval '1 day'),
  ('a0000000-0000-4000-8000-000000000002', 'sent', '{"step":0}', now() - interval '4 days'),
  ('a0000000-0000-4000-8000-000000000003', 'replied', '{"classification":"interested"}', now() - interval '4 days'),
  ('a0000000-0000-4000-8000-000000000004', 'stage_changed', '{"from":"replied","to":"meeting"}', now() - interval '7 days')
ON CONFLICT DO NOTHING;
