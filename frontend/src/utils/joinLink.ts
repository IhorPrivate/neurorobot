import { LANGUAGE, withLanguage } from '@/utils/language';

/**
 * The link a pupil opens to join, in the interface language of this page (feature 19).
 *
 * The teacher's panel and the projector show it as text and as a QR code; a pupil who opens it gets
 * the lesson's language without touching the switch. Recovery and reconnect links are not built here.
 *
 * @param joinUrl - the join URL as the server sent it (`<base>/player/join?code=<code>`)
 * @returns the absolute URL with `?lang=` of this page, the code and the rest kept
 */
export function pupilJoinUrl(joinUrl: string): string {
  return withLanguage(joinUrl, LANGUAGE);
}
