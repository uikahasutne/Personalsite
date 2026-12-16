// Read-only phase two preflight. Never send credentials or follow redirects.
import assert from 'node:assert/strict'

const routes = [
  [8080, '/articles?page=1&size=1', 'page'],
  [5173, '/articles?page=1&size=1', 'page'],
  [5173, '/categories', 'terms'],
  [5173, '/tags', 'terms'],
  [5173, '/archives', 'months'],
  [5173, '/articles?page=0', 'invalid'],
  [5174, '/admin/articles', 'private'],
]

async function check([port, path, kind]) {
  const res = await fetch(`http://127.0.0.1:${port}/api/v1${path}`, {
    redirect: 'error', signal: AbortSignal.timeout(8000), headers: { Accept: 'application/json' },
  })
  const status = { private: 401, invalid: 400 }[kind] ?? 200
  assert.equal(res.status, status, `HTTP ${res.status}, expected ${status}`)
  const id = res.headers.get('x-request-id')
  assert.ok(id, 'missing request id')
  const body = await res.json()
  if (kind === 'private' || kind === 'invalid') {
    assert.equal(body.code, kind === 'private' ? 'UNAUTHORIZED' : 'VALIDATION_ERROR')
    assert.equal(body.requestId, id)
  } else if (kind === 'page') {
    assert.equal(body.page, 1)
    assert.equal(body.size, 1)
    assert.ok(Number.isSafeInteger(body.total) && body.total >= 0)
    assert.ok(Array.isArray(body.items))
    assert.equal(body.items.length, Math.min(1, body.total))
    for (const item of body.items) {
      assert.ok(typeof item.id === 'string' && /^\d+$/.test(item.id))
      assert.ok(item.title && item.slug && Number.isFinite(Date.parse(item.publishedAt)))
    }
  } else {
    assert.ok(Array.isArray(body))
    for (const row of body) {
      assert.ok(Number.isSafeInteger(row.articleCount) && row.articleCount > 0)
      if (kind === 'months') assert.match(row.month, /^\d{4}-(0[1-9]|1[0-2])$/)
      else assert.ok(typeof row.id === 'string' && /^\d+$/.test(row.id) && row.name)
    }
  }
}

const checks = await Promise.allSettled(routes.map(check))
for (const [index, result] of checks.entries()) {
  const [port, path] = routes[index]
  if (result.status === 'rejected') {
    process.exitCode = 1
    console.error('FAIL', port, path, result.reason.message)
  } else console.log('PASS', port, path)
}
