import { z } from 'zod';
import { env } from '../config/env.js';
import type { Db } from '../db/pool.js';
import { badRequest } from './errors.js';

const isoDate = z.string().regex(/^\d{4}-\d{2}-\d{2}$/, 'Use a date like 2026-12-31');

/** `?from=YYYY-MM-DD&to=YYYY-MM-DD` (inclusive, in the app's time zone). Both default to today. */
export const periodQuery = z.object({ from: isoDate.optional(), to: isoDate.optional() });

export interface Period {
  fromDate: string;
  toDate: string;
  /** Start of fromDate, as an instant. */
  from: Date;
  /** Start of the day after toDate, as an instant (exclusive bound). */
  to: Date;
}

export async function resolvePeriod(db: Db, q: { from?: string; to?: string }): Promise<Period> {
  const { rows } = await db.query<{ from_date: string; to_date: string; from_ts: Date; to_ts: Date }>(
    `WITH d AS (
       SELECT COALESCE($1::date, (now() AT TIME ZONE $3)::date) AS f,
              COALESCE($2::date, $1::date, (now() AT TIME ZONE $3)::date) AS t
     )
     SELECT f::text AS from_date, t::text AS to_date,
            (f::timestamp AT TIME ZONE $3) AS from_ts,
            ((t + 1)::timestamp AT TIME ZONE $3) AS to_ts
       FROM d`,
    [q.from ?? null, q.to ?? null, env.appTimezone],
  );
  const r = rows[0]!;
  if (r.from_date > r.to_date) throw badRequest('"from" must be on or before "to"', { fields: { from: 'After "to"' } });
  return { fromDate: r.from_date, toDate: r.to_date, from: r.from_ts, to: r.to_ts };
}
