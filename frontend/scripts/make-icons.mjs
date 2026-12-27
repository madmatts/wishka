/**
 * Draws the app icons (design P7 pwa-assets) from the logo mark into public/. Run after a change of the logo:
 * `node scripts/make-icons.mjs`. Uses the Chromium that Playwright installs, so there is no extra dependency.
 */
import { mkdir, writeFile } from 'node:fs/promises'
import { chromium } from '@playwright/test'

const STRINGS = 'M17 25C18 19 21 15 25 11M31 27C30 21 28 16 25 11'
const LEAF = 'M25 11c3.5-4 9.5-4 12-.5-3.5 3.2-9 3.4-12 .5z'

function mark({ strings, leaf, left, right }) {
  return `<path d="${STRINGS}" fill="none" stroke="${strings}" stroke-width="2.6" stroke-linecap="round"/><path d="${LEAF}" fill="${leaf}"/><circle cx="16.5" cy="31.5" r="7.5" fill="${left}"/><circle cx="31.5" cy="33" r="7.5" fill="${right}"/>`
}
const COLOURS = { strings: '#741B3C', leaf: '#F0A52C', left: '#AE2A57', right: '#CB4370' }
const single = (colour) => ({ strings: colour, leaf: colour, left: colour, right: colour })

/** `scale` shrinks the mark around the centre; `radius` is in the 48-unit view box, `null` = no background. */
function svg({ colours = COLOURS, scale = 0.86, radius = null }) {
  const background =
    radius === null ? '' : `<rect width="48" height="48" rx="${radius}" fill="#FFF8EB"/>`
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48">${background}<g transform="translate(24 24) scale(${scale}) translate(-24 -24)">${mark(colours)}</g></svg>`
}

const ICONS = [
  { file: 'icons/icon-192.png', size: 192, radius: 10 },
  { file: 'icons/icon-512.png', size: 512, radius: 10 },
  // Launchers cut a circle of 80% out of it, so the mark is smaller.
  { file: 'icons/maskable-512.png', size: 512, radius: 0, scale: 0.72 },
  { file: 'icons/monochrome-512.png', size: 512, colours: single('#000000') },
  { file: 'icons/apple-touch-icon.png', size: 180, radius: 0 },
  { file: 'icons/push-icon-96.png', size: 96, radius: 24 },
  { file: 'icons/push-badge-96.png', size: 96, colours: single('#FFFFFF'), scale: 1 },
]

const target = new URL('../public/', import.meta.url)
await mkdir(new URL('icons/', target), { recursive: true })
await writeFile(new URL('favicon.svg', target), `${svg({ radius: 10, scale: 0.94 })}\n`)

const browser = await chromium.launch()
const page = await browser.newPage()

async function png(size, options) {
  await page.setViewportSize({ width: size, height: size })
  await page.setContent(
    `<style>*{margin:0}svg{display:block;width:${size}px;height:${size}px}</style>${svg(options)}`,
  )
  return page.screenshot({ omitBackground: true })
}

for (const { file, size, ...options } of ICONS) {
  await writeFile(new URL(file, target), await png(size, options))
}

// An .ico is a small header in front of a PNG.
const small = await png(32, { radius: 10, scale: 0.94 })
const header = Buffer.alloc(22)
header.writeUInt16LE(1, 2)
header.writeUInt16LE(1, 4)
header.writeUInt8(32, 6)
header.writeUInt8(32, 7)
header.writeUInt16LE(1, 10)
header.writeUInt16LE(32, 12)
header.writeUInt32LE(small.length, 14)
header.writeUInt32LE(header.length, 18)
await writeFile(new URL('favicon.ico', target), Buffer.concat([header, small]))

await browser.close()
