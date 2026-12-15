/** Wrap an async Express handler so rejected promises go to the error handler. */
export const ah = (fn) => (req, res, next) => Promise.resolve(fn(req, res, next)).catch(next);
