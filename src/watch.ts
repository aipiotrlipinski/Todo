// Watch (Wear OS) sync. The phone sends one snapshot of the coming days; the watch sends back small actions
// ("ticked", "added"), which wait in the Data Layer until this app is open and applies them.
// Format shared with android/wear/.../Model.kt — change both sides together.
import { createTaskFromParsed, setRoutineMark, type RoutineMark } from './actions';
import { addDays, toISO } from './dates';
import { db } from './db';
import { tone } from './palette';
import { parseQuickAdd } from './parser';
import { nextDueAfterDone } from './recurrence';
import { checkId } from './routines';
import { sortTasks } from './selectors';
import type { Project, Routine, RoutineCheck, Task } from './types';

/** How many days ahead the watch knows, so it is right even when the phone app was not opened. */
export const WATCH_DAYS = 14;
const MAX_TASKS = 150; // a Data Layer item holds up to 100 KB
const cut = (s: string, n = 140) => (s.length > n ? s.slice(0, n - 1) + '…' : s);

export interface WatchTask {
  id: string;
  title: string;
  due: string | null;
  time: string | null;
  priority: number;
  estimate: number | null;
  color: string | null;
  project: string | null;
  repeats: boolean;
  /** day it was completed, null = open */
  doneOn: string | null;
}

export interface WatchSnapshot {
  v: 1;
  style: 'granat' | 'zielen';
  routines: { id: string; name: string; weekdays: number[]; part: Routine['part'] }[];
  /** `${routineId}|${date}` → true ✓ / false ✗ */
  marks: Record<string, boolean>;
  tasks: WatchTask[];
}

export type WatchAction =
  | { type: 'routine'; id: string; date: string; mark: RoutineMark; at: number }
  | { type: 'task'; id: string; due: string | null; done: boolean; day: string; at: number }
  | { type: 'add'; id: string; text: string; day: string; at: number };

export function buildSnapshot(
  d: { tasks: Task[]; projects: Project[]; routines: Routine[]; checks: RoutineCheck[] },
  today: string,
  style: WatchSnapshot['style'],
): WatchSnapshot {
  const last = addDays(today, WATCH_DAYS - 1);
  const yesterday = addDays(today, -1);
  const projects = new Map(d.projects.map((p) => [p.id, p]));
  const doneOn = (t: Task) => (t.status === 'done' && t.completedAt ? toISO(new Date(t.completedAt)) : null);
  const open = d.tasks.filter((t) => t.status === 'open' && t.due && t.due <= last);
  // The nearest days matter most if there are too many; within a day the order is the same as on the phone.
  open.sort((a, b) => Number(a.due! > today) - Number(b.due! > today) || (a.due! > today ? a.due!.localeCompare(b.due!) : 0) || sortTasks(a, b));
  const done = d.tasks.filter((t) => doneOn(t) === today).sort((a, b) => b.completedAt! - a.completedAt!);
  const active = d.routines.filter((r) => r.status === 'active').sort((a, b) => a.order - b.order);
  const ids = new Set(active.map((r) => r.id));
  return {
    v: 1,
    style,
    routines: active.map((r) => ({ id: r.id, name: cut(r.name), weekdays: r.weekdays, part: r.part })),
    marks: Object.fromEntries(d.checks.filter((c) => c.date >= yesterday && ids.has(c.routineId)).map((c) => [c.id, !c.missed])),
    tasks: [...done.slice(0, 30), ...open].slice(0, MAX_TASKS).map((t) => {
      const p = t.projectId ? projects.get(t.projectId) : undefined;
      return {
        id: t.id,
        title: cut(t.title),
        due: t.due,
        time: t.time,
        priority: t.priority,
        estimate: t.estimate,
        color: p ? tone(p.color) : null,
        project: p ? cut(p.name, 40) : null,
        repeats: !!t.recurrence,
        doneOn: doneOn(t),
      };
    }),
  };
}

export async function readSnapshot(style: WatchSnapshot['style'], today = toISO(new Date())): Promise<WatchSnapshot> {
  const [tasks, projects, routines, checks] = await Promise.all([
    db.tasks.toArray(),
    db.projects.toArray(),
    db.routines.toArray(),
    db.routineChecks.where('date').aboveOrEqual(addDays(today, -1)).toArray(),
  ]);
  return buildSnapshot({ tasks, projects, routines, checks }, today, style);
}

/** Applies one action from the watch. Safe to repeat: the same action twice changes nothing the second time. */
export async function applyWatchAction(a: WatchAction): Promise<void> {
  if (a.type === 'routine') {
    if (!(await db.routines.get(a.id))) return;
    const existing = await db.routineChecks.get(checkId(a.id, a.date));
    if (existing && existing.at > a.at) return; // marked later on the phone
    await setRoutineMark(a.id, a.date, a.mark);
    return;
  }
  if (a.type === 'task') {
    const t = await db.tasks.get(a.id);
    if (!t) return;
    if (t.recurrence) {
      // A repeating task moves to its next date; a different date than the watch saw = already moved.
      if (a.done && t.status === 'open' && t.due === a.due) {
        await db.tasks.update(t.id, { due: nextDueAfterDone(t.recurrence, t.due, a.day), updatedAt: Date.now() });
      } else if (!a.done && a.due && t.due === nextDueAfterDone(t.recurrence, a.due, a.day)) {
        // Unticked after the phone had already moved it. Any other date means it was rescheduled by hand — leave it.
        await db.tasks.update(t.id, { due: a.due, updatedAt: Date.now() });
      }
      return;
    }
    if (a.done && t.status === 'open') await db.tasks.update(t.id, { status: 'done', completedAt: a.at, updatedAt: Date.now() });
    if (!a.done && t.status === 'done') await db.tasks.update(t.id, { status: 'open', completedAt: null, updatedAt: Date.now() });
    return;
  }
  if (await db.tasks.get(a.id)) return;
  const [projects, stages, labels] = await Promise.all([db.projects.toArray(), db.stages.toArray(), db.labels.toArray()]);
  const parsed = parseQuickAdd(a.text, { today: a.day, projects, stages, labels });
  const title = parsed.title || a.text.trim();
  if (!title) return;
  await createTaskFromParsed({ ...parsed, title: title[0].toUpperCase() + title.slice(1) }, { id: a.id });
}

/** Checks the shape of what came from the watch; anything unknown is ignored. */
export function readAction(json: string): WatchAction | null {
  try {
    const a = JSON.parse(json);
    if (!a || typeof a.id !== 'string' || typeof a.at !== 'number') return null;
    if (a.type === 'routine' && typeof a.date === 'string') return { type: 'routine', id: a.id, date: a.date, mark: a.mark === 'done' || a.mark === 'missed' ? a.mark : null, at: a.at };
    if (a.type === 'task' && typeof a.day === 'string') return { type: 'task', id: a.id, due: typeof a.due === 'string' ? a.due : null, done: !!a.done, day: a.day, at: a.at };
    if (a.type === 'add' && typeof a.text === 'string' && typeof a.day === 'string') return { type: 'add', id: a.id, text: a.text, day: a.day, at: a.at };
  } catch {
    /* not ours */
  }
  return null;
}
