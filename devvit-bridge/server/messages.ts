/**
 * devvit-bridge: the messages between a game in a Reddit web view and its Devvit server. The game's
 * side is `DevvitEnvelope` in Kotlin; change both together.
 *
 * Game → server: POST `/api/<request>` with `{ type: '<request>', data }`
 * Server → game: `{ type: '<request>_response', data }` or `ErrorReply`, both with HTTP 200
 */

/** Body of a request from the game. */
export interface RequestEnvelope {
  type: string;
  data?: unknown;
}

export interface ResponseReply<T = unknown> {
  type: `${string}_response`;
  data: T;
}

export interface ErrorReply {
  type: `${string}_error`;
  /** For the game, e.g. `signed_out`. */
  code: string;
  /** True when the same request may succeed later; otherwise the answer is final. */
  retryable: boolean;
  /** For the player. */
  error: string;
}
