import { getImage } from 'astro:assets';
import map from '../assets/screens/map.png';

export const HERO_IMAGE_WIDTHS = [260, 400, 600, 720];
export const HERO_IMAGE_SIZES = '(min-width: 1024px) 320px, 300px';

export async function getHeroImagePreload() {
  const image = await getImage({
    src: map,
    widths: HERO_IMAGE_WIDTHS,
    width: 600,
    sizes: HERO_IMAGE_SIZES,
    format: 'webp',
    quality: 78,
  });

  return {
    href: image.src,
    srcset: image.srcSet.attribute,
    sizes: HERO_IMAGE_SIZES,
    type: 'image/webp',
  };
}
