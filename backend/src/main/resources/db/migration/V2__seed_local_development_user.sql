INSERT INTO users (id, email, timezone, default_currency)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'local@spendsense.invalid',
    'Asia/Kolkata',
    'INR'
)
ON CONFLICT (id) DO NOTHING;
