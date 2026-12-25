// What the Worker keeps, one JSON value under each name, in the D1 database of store.sql.

/** The value under [name], or null: also when it cannot be read, which is then as if there was none. */
export async function load(env, name) {
  try {
    return JSON.parse((await env.STORE.prepare('SELECT value FROM kept WHERE name = ?').bind(name).first('value')) ?? 'null')
  } catch (e) {
    console.error('load', name, String(e))
    return null
  }
}

export const save = async (env, name, value) =>
  env.STORE.prepare('INSERT INTO kept (name, value) VALUES (?, ?) ON CONFLICT(name) DO UPDATE SET value = excluded.value').bind(name, JSON.stringify(value)).run()
