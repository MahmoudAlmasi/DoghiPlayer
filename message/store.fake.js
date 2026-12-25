/** A D1 database for the tests: the one table of store.sql, in memory. */
export function fakeStore(held = new Map()) {
  return {
    held,
    prepare: (sql) => ({
      bind: (name, value) => ({
        first: async () => held.get(name) ?? null,
        run: async () => {
          if (!sql.startsWith('INSERT')) throw new Error(sql)
          held.set(name, value)
        },
      }),
    }),
  }
}
