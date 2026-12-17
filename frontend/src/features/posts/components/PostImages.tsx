import { useState } from 'react'
import type { PostImage } from '../../../api/posts'
import { ImageLightbox } from './ImageLightbox'

/**
 * 投稿の画像（S03・S04、F04）。1 枚は横長、2〜4 枚は 2 列に並べる（3 枚は 1 枚目を縦長に）。
 * 押すと拡大表示する。1 枚のときは幅・高さで枠の比率を決め、読み込み中に表示がずれないようにする。
 */
export function PostImages({ images }: { images: PostImage[] }) {
  const [open, setOpen] = useState<number | null>(null)
  if (images.length === 0) return null
  const single = images.length === 1

  return (
    <>
      <div
        className={`mt-2 grid gap-0.5 overflow-hidden rounded-2xl border border-line ${
          single ? 'grid-cols-1' : 'grid-cols-2'
        }`}
      >
        {images.map((image, i) => (
          <button
            key={image.url}
            type="button"
            aria-label={`画像${i + 1}を拡大`}
            onClick={() => setOpen(i)}
            className={`block cursor-zoom-in bg-hover ${images.length === 3 && i === 0 ? 'row-span-2' : ''}`}
            style={
              single
                ? { aspectRatio: `${image.width} / ${image.height}`, maxHeight: 510 }
                : { aspectRatio: images.length === 3 && i === 0 ? undefined : '16 / 10' }
            }
          >
            <img
              src={image.url}
              alt=""
              width={image.width}
              height={image.height}
              loading="lazy"
              className="size-full object-cover"
            />
          </button>
        ))}
      </div>
      {open !== null && (
        <ImageLightbox
          images={images}
          index={open}
          onChange={setOpen}
          onClose={() => setOpen(null)}
        />
      )}
    </>
  )
}
