# API

The local backend listens on `127.0.0.1:8080` by default. It currently uses a single synthetic local owner; authentication is not implemented. Do not expose this API to other users or networks until authentication and authorization are in place.

## Health

### `GET /health`

Checks database connectivity and returns a short status without connection details.

## Transactions

### `POST /api/v1/transactions`

Creates a manual transaction for the local owner. Returns `201 Created` and the created transaction.

Example request:

```json
{
  "transactionDate": "2026-12-05",
  "amount": 425.50,
  "type": "EXPENSE",
  "description": "Groceries",
  "merchant": "Local Market",
  "categoryId": null,
  "accountLabel": "Everyday account",
  "notes": "Weekly shopping"
}
```

Required fields are `transactionDate`, positive `amount` (up to 2 decimal places), `type`, and non-blank `description`. `type` is one of `INCOME`, `EXPENSE`, `REFUND`, `REVERSAL`, `TRANSFER`, or `UNKNOWN`. `merchant`, `categoryId`, `accountLabel`, and `notes` are optional. A supplied category must exist, be active, belong to the local user or be a system category, and be compatible with the transaction type.

### `GET /api/v1/transactions/{id}`

Retrieves a transaction by UUID for the local owner. Returns `404 Not Found` when it does not exist or is not owned by that user.

## Errors

Errors use a consistent JSON body with `timestamp`, `status`, `error`, `message`, `path`, and `fieldErrors`. Invalid request bodies return `400`, missing resources return `404`, category business-rule violations return `422`, and unexpected failures return a sanitized `500` response.
