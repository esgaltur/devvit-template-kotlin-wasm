/**
 * An error the game is told about: `code` for the game, the message for the player. Anything else
 * that a handler throws reaches the game as a retryable `server_error`, without its details.
 */
export class RequestError extends Error {
  constructor(
    readonly code: string,
    message: string,
    /** True when the same request may succeed later. */
    readonly retryable = false,
  ) {
    super(message);
  }
}
