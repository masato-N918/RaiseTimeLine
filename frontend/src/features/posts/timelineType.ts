import type { TimelineType } from '../../api/posts'

/** URL の ?tab= からタイムラインの種類を読む。ない・知らない値なら「すべて」（F06）。 */
export function timelineTypeOf(search: URLSearchParams): TimelineType {
  return search.get('tab') === 'following' ? 'following' : 'all'
}
