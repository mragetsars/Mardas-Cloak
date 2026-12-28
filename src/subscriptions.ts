/** A registration has an independent lifetime, even when callbacks are reused. */
export function subscribe<T extends unknown[]>(listeners: Set<(...args: T) => void>, fn: (...args: T) => void): () => void {
  const callback = (...args: T) => fn(...args);
  listeners.add(callback);
  return () => { listeners.delete(callback); };
}
