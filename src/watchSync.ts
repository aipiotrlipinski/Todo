import { Capacitor, registerPlugin, type PluginListenerHandle } from '@capacitor/core';
import { liveQuery } from 'dexie';
import { applyWatchAction, readAction, readSnapshot } from './watch';

// Android app only: keeps the watch up to date and takes over what was ticked there.
interface Item { uri: string; json: string }
export interface WatchStatus { connected: boolean; name: string; installed: boolean }
interface PlanWatch {
  send(o: { json: string }): Promise<void>;
  pending(): Promise<{ items: Item[] }>;
  ack(o: { items: Item[] }): Promise<void>;
  status(): Promise<WatchStatus>;
  addListener(event: 'actions', cb: () => void): Promise<PluginListenerHandle>;
}

const Watch = registerPlugin<PlanWatch>('PlanWatch');

export const hasWatchSupport = () => Capacitor.isNativePlatform() && Capacitor.isPluginAvailable('PlanWatch');
export const watchStatus = () => Watch.status();

let lastSent = '';

const styleNow = () => (document.documentElement.dataset.style === 'zielen' ? 'zielen' : 'granat');

export async function sendToWatch(force = false) {
  const body = await readSnapshot(styleNow());
  const json = JSON.stringify(body);
  if (!force && json === lastSent) return;
  await Watch.send({ json: JSON.stringify({ ...body, at: Date.now() }) });
  lastSent = json;
}

/** Applies what waits from the watch, sends the new state, and only then clears the queue. */
async function pull() {
  const { items } = await Watch.pending();
  if (items.length) {
    const actions = items.map((i) => readAction(i.json)).filter((a) => a !== null);
    actions.sort((a, b) => a.at - b.at);
    for (const a of actions) await applyWatchAction(a);
  }
  await sendToWatch(items.length > 0);
  if (items.length) await Watch.ack({ items });
}

export function initWatch() {
  if (!hasWatchSupport()) return;
  // One at a time: a tick that comes in while another is being applied waits for its turn.
  let chain: Promise<unknown> = Promise.resolve();
  const run = (job: () => Promise<unknown>) => {
    chain = chain.then(job).catch(() => {}); // no watch paired — the app works as before
  };
  let timer = 0;
  const changed = () => {
    window.clearTimeout(timer);
    timer = window.setTimeout(() => run(() => sendToWatch()), 500);
  };
  run(pull);
  Watch.addListener('actions', () => run(pull)).catch(() => {});
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') run(pull);
    else run(() => sendToWatch());
  });
  liveQuery(() => readSnapshot('granat')).subscribe({ next: changed, error: () => {} });
  new MutationObserver(changed).observe(document.documentElement, { attributes: true, attributeFilter: ['data-style'] });
}
