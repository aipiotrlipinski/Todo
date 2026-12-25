import 'fake-indexeddb/auto';
import { beforeEach, describe, expect, it } from 'vitest';
import { createRoutine, setRoutineMark } from './actions';
import { db } from './db';
import type { Project, Task } from './types';
import { applyWatchAction, buildSnapshot, readAction, readSnapshot } from './watch';

const TODAY = '2026-12-25'; // Friday
const noon = (d: string) => new Date(d + 'T12:00').getTime();

const task = (over: Partial<Task>): Task => ({
  id: 't', title: 'Zadanie', notes: '', projectId: null, stageId: null, parentId: null, due: TODAY, time: null, priority: 4, labels: [],
  estimate: null, recurrence: null, status: 'open', completedAt: null, order: 0, createdAt: 0, updatedAt: 0, ...over,
});
const project: Project = { id: 'p', name: 'Magazyn', parentId: null, color: '#2f7be5', goal: '', goalId: null, due: null, status: 'active', order: 0, createdAt: 0, updatedAt: 0 };
const snap = (tasks: Task[]) => buildSnapshot({ tasks, projects: [project], routines: [], checks: [] }, TODAY, 'granat');

beforeEach(async () => {
  await Promise.all(db.tables.map((t) => t.clear()));
});

describe('lista dla zegarka', () => {
  it('zaległe i dzisiejsze najpierw, potem kolejne dni; bez daty i za daleko — nie', () => {
    const s = snap([
      task({ id: 'za-tydzien', due: '2026-12-31', priority: 1 }),
      task({ id: 'dzis', priority: 2, projectId: 'p' }),
      task({ id: 'zalegle', due: '2026-12-20', priority: 1 }),
      task({ id: 'bez-daty', due: null }),
      task({ id: 'daleko', due: '2027-02-01' }),
      task({ id: 'jutro', due: '2026-12-26' }),
    ]);
    expect(s.tasks.map((t) => t.id)).toEqual(['zalegle', 'dzis', 'jutro', 'za-tydzien']);
    expect(s.tasks[1]).toMatchObject({ project: 'Magazyn', color: '#1f5fae', doneOn: null });
  });

  it('zrobione dziś zostają, zrobione wcześniej nie', () => {
    const s = snap([
      task({ id: 'a', status: 'done', completedAt: noon(TODAY) }),
      task({ id: 'b', status: 'done', completedAt: noon('2026-12-24') }),
    ]);
    expect(s.tasks.map((t) => [t.id, t.doneOn])).toEqual([['a', TODAY]]);
  });

  it('mieści się w limicie 100 KB nawet przy bardzo wielu zadaniach', () => {
    const s = snap(Array.from({ length: 900 }, (_, i) => task({ id: crypto.randomUUID(), title: 'ą'.repeat(400), order: i, projectId: 'p' })));
    expect(new TextEncoder().encode(JSON.stringify(s)).length).toBeLessThan(95_000);
  });

  it('rutyny z oceną ✓ i ✗', async () => {
    const a = await createRoutine('Siłownia', [0, 2, 4], 'evening');
    const b = await createRoutine('Woda');
    await setRoutineMark(a.id, TODAY, 'done');
    await setRoutineMark(b.id, TODAY, 'missed');
    const s = await readSnapshot('zielen', TODAY);
    expect(s.style).toBe('zielen');
    expect(s.routines.map((r) => [r.name, r.weekdays, r.part])).toEqual([['Siłownia', [0, 2, 4], 'evening'], ['Woda', [], null]]);
    expect(s.marks).toEqual({ [`${a.id}|${TODAY}`]: true, [`${b.id}|${TODAY}`]: false });
  });
});

describe('odhaczenia z zegarka', () => {
  it('zadanie: zrobione o godzinie z zegarka, dwa razy to samo nic nie psuje, można cofnąć', async () => {
    await db.tasks.add(task({ id: 'x' }));
    const at = noon(TODAY);
    const done = { type: 'task', id: 'x', due: TODAY, done: true, day: TODAY, at } as const;
    await applyWatchAction(done);
    await applyWatchAction({ ...done, at: at + 5000 });
    expect(await db.tasks.get('x')).toMatchObject({ status: 'done', completedAt: at });
    await applyWatchAction({ ...done, done: false });
    expect(await db.tasks.get('x')).toMatchObject({ status: 'open', completedAt: null });
  });

  it('powtarzalne: przechodzi na następny termin tylko raz; cofnięcie przywraca termin', async () => {
    await db.tasks.add(task({ id: 'x', recurrence: { kind: 'daily', interval: 1 } }));
    const done = { type: 'task', id: 'x', due: TODAY, done: true, day: TODAY, at: 1 } as const;
    await applyWatchAction(done);
    await applyWatchAction(done);
    expect((await db.tasks.get('x'))!.due).toBe('2026-12-26');
    await applyWatchAction({ ...done, done: false });
    expect((await db.tasks.get('x'))!.due).toBe(TODAY);
  });

  it('powtarzalne przełożone ręcznie na telefonie: cofnięcie z zegarka go nie rusza', async () => {
    await db.tasks.add(task({ id: 'x', due: '2026-12-29', recurrence: { kind: 'daily', interval: 1 } }));
    await applyWatchAction({ type: 'task', id: 'x', due: TODAY, done: false, day: TODAY, at: 1 });
    expect((await db.tasks.get('x'))!.due).toBe('2026-12-29');
  });

  it('rutyna: ✓, ✗, zdjęcie oceny; późniejsza ocena z telefonu wygrywa', async () => {
    const r = await createRoutine('Woda');
    const id = `${r.id}|${TODAY}`;
    const soon = Date.now() + 60_000;
    await applyWatchAction({ type: 'routine', id: r.id, date: TODAY, mark: 'missed', at: soon });
    expect((await db.routineChecks.get(id))!.missed).toBe(true);
    await applyWatchAction({ type: 'routine', id: r.id, date: TODAY, mark: 'done', at: 5 });
    expect((await db.routineChecks.get(id))!.missed).toBe(true);
    await applyWatchAction({ type: 'routine', id: r.id, date: TODAY, mark: null, at: soon + 1 });
    expect(await db.routineChecks.get(id)).toBeUndefined();
    await applyWatchAction({ type: 'routine', id: 'nie-ma', date: TODAY, mark: 'done', at: 1 });
    expect(await db.routineChecks.count()).toBe(0);
  });

  it('podyktowane zadanie: data i godzina z tekstu, bez daty do Skrzynki, bez duplikatów', async () => {
    const a = { type: 'add', id: 'n1', text: 'kup mleko jutro o 17', day: TODAY, at: 1 } as const;
    await applyWatchAction(a);
    await applyWatchAction(a);
    await applyWatchAction({ ...a, id: 'n2', text: 'zadzwoń do Marka' });
    expect(await db.tasks.count()).toBe(2);
    expect(await db.tasks.get('n1')).toMatchObject({ title: 'Kup mleko', due: '2026-12-26', time: '17:00' });
    expect(await db.tasks.get('n2')).toMatchObject({ title: 'Zadzwoń do Marka', due: null, projectId: null });
  });

  it('nieznane lub uszkodzone wpisy są pomijane', () => {
    expect(readAction('{')).toBeNull();
    expect(readAction('{"type":"inne","id":"a","at":1}')).toBeNull();
    expect(readAction('{"type":"routine","id":"a","date":"2026-12-25","mark":"cos","at":1}')).toMatchObject({ mark: null });
  });
});
