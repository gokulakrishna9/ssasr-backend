import { useCallback, useEffect, useMemo, useState } from 'react';
import type { KeyboardEvent, ReactNode } from 'react';
import useEmblaCarousel from 'embla-carousel-react';
import Autoplay from 'embla-carousel-autoplay';
import Box from '@mui/material/Box';
import IconButton from '@mui/material/IconButton';
import Link from '@mui/material/Link';
import Typography from '@mui/material/Typography';
import ArrowBackIosNewIcon from '@mui/icons-material/ArrowBackIosNew';
import ArrowForwardIosIcon from '@mui/icons-material/ArrowForwardIos';
import PauseIcon from '@mui/icons-material/Pause';
import PlayArrowIcon from '@mui/icons-material/PlayArrow';
import { Link as RouterLink } from 'react-router-dom';
import { CARD_RADIUS_FACTOR } from '../../../theme/templateTokens';
import { useReducedMotion } from '../../../utils/useReducedMotion';
import ComponentImage from '../ComponentImage';
import { DEFAULT_INTERVAL_SECONDS, presetOf } from './presets';
import type { CarouselConfig, CarouselSlide, PublicMediaRef } from './presets';

/** A slide's link: a path on this site goes through the router; other addresses are plain links. */
function SlideLink({ href, children }: { href: string | undefined; children: ReactNode }) {
  if (!href) return <>{children}</>;
  const sx = { display: 'block', color: 'inherit' };
  return href.startsWith('/') ? (
    <Link component={RouterLink} to={href} underline="none" sx={sx}>
      {children}
    </Link>
  ) : (
    <Link href={href} underline="none" sx={sx} rel="noopener noreferrer">
      {children}
    </Link>
  );
}

/**
 * A carousel section in one of its presets (layout spec, Requirement 11.13 to 11.16), built on Embla like the site's
 * other carousels. Accessibility: a labelled region with `aria-roledescription="carousel"`, each slide a group named
 * "Slide 2 of 5", labelled arrow buttons, Left and Right keys, and a Pause/Play button whenever it plays by itself.
 * It does not play by itself for a Visitor who asks for reduced motion, and it stops while the pointer is over it or
 * focus is inside it.
 */
export default function CarouselRenderer({ config, label }: { config: CarouselConfig; label?: string }) {
  const preset = presetOf(config.preset);
  const slides = useMemo(() => (config.slides ?? []).filter((s): s is CarouselSlide<PublicMediaRef> => Boolean(s?.image?.src)), [config.slides]);
  const count = slides.length;
  const multiple = count > 1;
  const reduceMotion = useReducedMotion();
  const autoplay = Boolean(config.autoplay) && multiple && !reduceMotion;
  const delay = (config.intervalSeconds ?? DEFAULT_INTERVAL_SECONDS) * 1000;

  const plugins = useMemo(
    () => (autoplay ? [Autoplay({ delay, stopOnMouseEnter: true, stopOnFocusIn: true, stopOnInteraction: false })] : []),
    [autoplay, delay],
  );
  const [emblaRef, emblaApi] = useEmblaCarousel({ loop: multiple, align: 'start', watchDrag: multiple }, plugins);
  const [selected, setSelected] = useState(0);
  const [snaps, setSnaps] = useState<number[]>([]);
  const [playing, setPlaying] = useState(autoplay);
  useEffect(() => setPlaying(autoplay), [autoplay]);

  useEffect(() => {
    if (!emblaApi) return undefined;
    const sync = () => {
      setSelected(emblaApi.selectedScrollSnap());
      setSnaps(emblaApi.scrollSnapList?.() ?? []);
    };
    sync();
    emblaApi.on('select', sync);
    emblaApi.on('reInit', sync);
    return () => {
      emblaApi.off('select', sync);
      emblaApi.off('reInit', sync);
    };
  }, [emblaApi]);

  const prev = useCallback(() => emblaApi?.scrollPrev(), [emblaApi]);
  const next = useCallback(() => emblaApi?.scrollNext(), [emblaApi]);
  const togglePlay = () => {
    const plugin = (emblaApi?.plugins?.() as { autoplay?: { play: () => void; stop: () => void } } | undefined)?.autoplay;
    if (playing) plugin?.stop();
    else plugin?.play();
    setPlaying(!playing);
  };
  const onKeyDown = (e: KeyboardEvent<HTMLElement>) => {
    if (!multiple || e.altKey || e.ctrlKey || e.metaKey) return;
    if (e.key === 'ArrowLeft') {
      e.preventDefault();
      prev();
    } else if (e.key === 'ArrowRight') {
      e.preventDefault();
      next();
    }
  };

  if (count === 0) return null;
  const radius = (t: { shape: { borderRadius: number | string } }) => `${Number(t.shape.borderRadius) * CARD_RADIUS_FACTOR}px`;
  const dots = snaps.length > 1 ? snaps : [];

  return (
    <Box
      role="region"
      aria-roledescription="carousel"
      aria-label={label ?? 'Image carousel'}
      onKeyDown={onKeyDown}
      data-carousel-preset={config.preset}
      data-card-exempt="carousel"
      sx={{ position: 'relative', width: '100%' }}
    >
      <Box ref={emblaRef} sx={{ overflow: 'hidden' }}>
        <Box sx={{ display: 'flex' }} aria-live={playing ? 'off' : 'polite'}>
          {slides.map((slide, i) => (
            <Box
              key={`${slide.image.id}-${i}`}
              role="group"
              aria-roledescription="slide"
              aria-label={`Slide ${i + 1} of ${count}`}
              sx={{ flex: { xs: `0 0 ${preset.slideBasis.xs}`, md: `0 0 ${preset.slideBasis.md}` }, minWidth: 0, px: preset.slideBasis.md === '100%' ? 0 : 1, boxSizing: 'border-box' }}
            >
              <SlideLink href={slide.link}>
                <Box sx={{ position: 'relative' }}>
                  <ComponentImage
                    image={slide.image}
                    fallbackAlt={slide.caption ?? ''}
                    sx={{ display: 'block', width: '100%', height: 'auto', aspectRatio: preset.aspectRatio, objectFit: 'cover', borderRadius: radius, userSelect: 'none' }}
                  />
                  {slide.caption && preset.caption === 'over' && (
                    <Box
                      sx={{
                        position: { xs: 'static', md: 'absolute' },
                        left: { md: 16 },
                        bottom: { md: 16 },
                        maxWidth: { md: '60%' },
                        mt: { xs: 1, md: 0 },
                        p: { xs: 0, md: 2 },
                        bgcolor: { md: 'rgba(0, 0, 0, 0.6)' },
                        color: { xs: 'text.primary', md: 'common.white' },
                        borderRadius: radius,
                      }}
                    >
                      <Typography variant="body1" sx={{ color: 'inherit', m: 0 }}>
                        {slide.caption}
                      </Typography>
                    </Box>
                  )}
                </Box>
                {slide.caption && preset.caption === 'below' && (
                  <Typography variant="body2" sx={{ color: 'text.secondary', mt: 1, mb: 0 }}>
                    {slide.caption}
                  </Typography>
                )}
              </SlideLink>
            </Box>
          ))}
        </Box>
      </Box>

      {preset.thumbnails && multiple && (
        <Box sx={{ display: 'flex', gap: 1, mt: 1.5, overflowX: 'auto', pb: 0.5 }} aria-label="Pick a slide" role="group">
          {slides.map((slide, i) => (
            <Box
              key={`thumb-${slide.image.id}-${i}`}
              component="button"
              type="button"
              aria-label={`Show slide ${i + 1}`}
              aria-current={i === selected ? 'true' : undefined}
              onClick={() => emblaApi?.scrollTo(i)}
              sx={{
                flex: '0 0 auto',
                width: 96,
                p: 0,
                border: 2,
                borderColor: i === selected ? 'primary.main' : 'transparent',
                borderRadius: 1,
                bgcolor: 'transparent',
                cursor: 'pointer',
                opacity: i === selected ? 1 : 0.7,
              }}
            >
              <ComponentImage image={slide.image} sx={{ display: 'block', width: '100%', aspectRatio: '4 / 3', objectFit: 'cover', borderRadius: 0.5 }} />
            </Box>
          ))}
        </Box>
      )}

      {multiple && (
        <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'flex-end', gap: 0.5, pt: 1 }}>
          {autoplay && (
            <IconButton aria-label={playing ? 'Pause the slideshow' : 'Play the slideshow'} onClick={togglePlay} size="small" sx={{ mr: 'auto' }}>
              {playing ? <PauseIcon fontSize="small" /> : <PlayArrowIcon fontSize="small" />}
            </IconButton>
          )}
          <IconButton aria-label="Previous slide" onClick={prev} size="small">
            <ArrowBackIosNewIcon fontSize="small" />
          </IconButton>
          {dots.map((_, i) => (
            <Box
              key={`dot-${i}`}
              component="button"
              type="button"
              // The gallery shows several slides per position, so its dots go to a page of slides.
              aria-label={dots.length === count ? `Go to slide ${i + 1}` : `Go to page ${i + 1} of ${dots.length}`}
              aria-current={i === selected ? 'true' : undefined}
              onClick={() => emblaApi?.scrollTo(i)}
              sx={{ width: 10, height: 10, p: 0, border: 1, borderColor: 'text.secondary', borderRadius: '50%', cursor: 'pointer', bgcolor: i === selected ? 'text.secondary' : 'transparent' }}
            />
          ))}
          <IconButton aria-label="Next slide" onClick={next} size="small">
            <ArrowForwardIosIcon fontSize="small" />
          </IconButton>
        </Box>
      )}
    </Box>
  );
}
