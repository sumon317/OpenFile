(() => {
  'use strict';

  const REPO_OWNER = 'sumon317';
  const REPO_NAME = 'OpenFile';
  const RELEASES_PAGE_URL = `https://github.com/${REPO_OWNER}/${REPO_NAME}/releases`;
  const LATEST_RELEASE_URL = `${RELEASES_PAGE_URL}/latest`;
  const FALLBACK_VERSION = 'v2.2.12';
  const FALLBACK_SIZE = '17.7 MB';

  const prefersReducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
  const hasAnime = typeof window.anime === 'function';

  // Complete verified inventory of all 29 real OpenFile screenshots
  const SCREENSHOTS = [
    {
      id: 1,
      file: 'screenshots/Screenshot_2026-12-09-17-26-13-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Home Storage Dashboard',
      category: 'Storage & Files',
      orientation: 'portrait',
      caption: 'Internal Storage and SD card usage meters paired with a 3-column Categories & Quick Access grid in Matcha AMOLED.'
    },
    {
      id: 2,
      file: 'screenshots/Screenshot_2026-12-09-17-26-35-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Wi-Fi FTP Server Live',
      category: 'Networking',
      orientation: 'portrait',
      caption: 'Foreground FTP server exposing both Internal Storage (/device) and SD Card (/sdcard) to any PC or browser on your LAN.'
    },
    {
      id: 3,
      file: 'screenshots/Screenshot_2026-12-09-17-26-38-43_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'FTP Server Controls & Keystore',
      category: 'Networking',
      orientation: 'portrait',
      caption: 'Configure command port, passive port range, Android Keystore password, read/write access, idle auto-shutdown, and live logs.'
    },
    {
      id: 4,
      file: 'screenshots/Screenshot_2026-12-09-17-26-47-49_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Remote Shares & LAN Scanner',
      category: 'Networking',
      orientation: 'portrait',
      caption: 'Connect to FTP, FTPS, SFTP (SSH), and SMB2/3 servers with one-tap automatic LAN service discovery.'
    },
    {
      id: 5,
      file: 'screenshots/Screenshot_2026-12-09-17-27-29-14_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Applications & APK Manager',
      category: 'Storage & Files',
      orientation: 'portrait',
      caption: 'Search user and system packages, view target SDK and sizes, inspect app info, or export and share APKs.'
    },
    {
      id: 6,
      file: 'screenshots/Screenshot_2026-12-09-17-27-34-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Internal Storage File Browser',
      category: 'Storage & Files',
      orientation: 'portrait',
      caption: 'Full-width recursive search bar with recent queries, compact action strip, breadcrumbs, and 60/120fps scrolling.'
    },
    {
      id: 7,
      file: 'screenshots/Screenshot_2026-12-09-17-28-14-00_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Built-In PDF Reader',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Read multi-page PDF documents natively with a quick page scrubber, brightness/night toggle, and Open With handoff.'
    },
    {
      id: 8,
      file: 'screenshots/Screenshot_2026-12-09-17-28-17-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Distraction-Free PDF View',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Tap to hide chrome and read crisp full-width pages without leaving the file manager.'
    },
    {
      id: 9,
      file: 'screenshots/Screenshot_2026-12-09-17-28-55-56_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'DOCX Reader — Light Paper',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Open Word (.docx) documents directly with word counts, text search, and formatted headings.'
    },
    {
      id: 10,
      file: 'screenshots/Screenshot_2026-12-09-17-29-02-51_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'DOCX Reader — Dark Mode',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Switch long-form Word documents to low-glare dark mode in one tap.'
    },
    {
      id: 11,
      file: 'screenshots/Screenshot_2026-12-09-17-29-05-64_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'DOCX Reader — Sepia Comfort',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Warm sepia reading palette built for study notes, essays, and late-night review.'
    },
    {
      id: 12,
      file: 'screenshots/Screenshot_2026-12-09-17-29-13-54_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Syntax-Clear Code & Text Editor',
      category: 'Viewers & Docs',
      orientation: 'portrait',
      caption: 'Inspect and edit Java, Kotlin, JSON, XML, Markdown, and configuration files with line numbers.'
    },
    {
      id: 13,
      file: 'screenshots/Screenshot_2026-12-09-17-29-32-92_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Audio Library & Mini Player',
      category: 'Media Studio',
      orientation: 'portrait',
      caption: 'Browse music by All Files or Folders with a persistent swipe-controlled mini player anchored at the bottom.'
    },
    {
      id: 14,
      file: 'screenshots/Screenshot_2026-12-09-17-29-37-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Full Music Player Studio',
      category: 'Media Studio',
      orientation: 'portrait',
      caption: 'Normal Circle artwork, animated progress bars, live codec & bitrate telemetry, swipe gestures, and Up Next bar.'
    },
    {
      id: 15,
      file: 'screenshots/Screenshot_2026-12-09-17-29-53-08_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Quick Navigation Drawer',
      category: 'Storage & Files',
      orientation: 'portrait',
      caption: 'Jump directly across Home, Internal Storage, Recent Files, Favorites, Media categories, Apps, and Archives.'
    },
    {
      id: 16,
      file: 'screenshots/Screenshot_2026-12-09-17-29-59-38_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'App-Wide Themes & Appearance',
      category: 'Themes & Settings',
      orientation: 'portrait',
      caption: 'Choose from 12 Professional, Cute & Cozy, and Vibrant palettes across System, Light, Dark, and Pure Black AMOLED.'
    },
    {
      id: 17,
      file: 'screenshots/Screenshot_2026-12-09-17-30-06-03_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Browser & File Tap Controls',
      category: 'Themes & Settings',
      orientation: 'portrait',
      caption: 'Customize List/Grid defaults, media thumbnails, built-in viewer vs. system chooser behavior, and category grouping.'
    },
    {
      id: 18,
      file: 'screenshots/Screenshot_2026-12-09-17-30-09-25_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Keystore Vault & GitHub Updater',
      category: 'Themes & Settings',
      orientation: 'portrait',
      caption: 'Manage AES-256-GCM encrypted server credentials and update directly from GitHub Releases inside the app.'
    },
    {
      id: 19,
      file: 'screenshots/Screenshot_2026-12-09-17-30-16-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Music Studio Customizer',
      category: 'Themes & Settings',
      orientation: 'portrait',
      caption: 'Live studio preview to customize album art shape, visualizer pill, swipe sensitivity, and 10 animated progress bars.'
    },
    {
      id: 20,
      file: 'screenshots/Screenshot_2026-12-09-17-31-21-24_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Zip-Slip Hardened Archive Explorer',
      category: 'Storage & Files',
      orientation: 'portrait',
      caption: 'Browse, search, and selectively extract ZIP, 7Z, TAR, GZ, and XZ archives with live compression ratios and Zip-Slip protection.'
    },
    {
      id: 21,
      file: 'screenshots/Screenshot_2026-12-09-17-32-19-29_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Matcha Latte Daylight Theme',
      category: 'Themes & Settings',
      orientation: 'portrait',
      caption: 'Instant 0ms switching into soft, high-contrast daylight themes across storage cards and categories.'
    },
    {
      id: 22,
      file: 'screenshots/Screenshot_2026-12-09-17-32-58-62_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Now Playing Queue Sheet',
      category: 'Media Studio',
      orientation: 'portrait',
      caption: 'Swipe up inside the music player to inspect and jump directly to any track in an 850+ song queue.'
    },
    {
      id: 23,
      file: 'screenshots/Screenshot_2026-12-09-17-33-18-98_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Studio Equalizer & DSP',
      category: 'Media Studio',
      orientation: 'portrait',
      caption: '5-band acoustic equalizer (60Hz to 14kHz) paired with Bass Boost, 3D Virtualizer, and Preamp gain.'
    },
    {
      id: 24,
      file: 'screenshots/Screenshot_2026-12-09-17-33-38-84_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Active DSP Acoustic Presets',
      category: 'Media Studio',
      orientation: 'portrait',
      caption: 'Toggle between Flat, Studio Monitor, Cinema, and Bass Boost profiles live while music plays.'
    },
    {
      id: 25,
      file: 'screenshots/Screenshot_2026-12-09-17-34-50-69_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'FFmpeg Video Player + ASS Subtitles',
      category: 'Media Studio',
      orientation: 'landscape',
      caption: 'Native NextLib Media3 + libass video playback rendering rich styled anime and multi-track subtitles accurately.'
    },
    {
      id: 26,
      file: 'screenshots/Screenshot_2026-12-09-17-34-54-58_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Dual-Layer Styled Subtitles',
      category: 'Media Studio',
      orientation: 'landscape',
      caption: 'Renders top-positioned lyrics and bottom dialogue simultaneously with native libass typography.'
    },
    {
      id: 27,
      file: 'screenshots/Screenshot_2026-12-09-17-34-58-99_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Landscape Video Controls HUD',
      category: 'Media Studio',
      orientation: 'landscape',
      caption: 'Responsive gesture controls, frame-accurate seeking, screen lock, aspect ratio, and Picture-in-Picture.'
    },
    {
      id: 28,
      file: 'screenshots/Screenshot_2026-12-09-17-35-05-37_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Multi-Audio Track Selector',
      category: 'Media Studio',
      orientation: 'landscape',
      caption: 'Switch between embedded MKV/MP4 audio language streams or mute audio on the fly.'
    },
    {
      id: 29,
      file: 'screenshots/Screenshot_2026-12-09-17-35-09-67_d3c34f2b26ab8e22bd7a0843629353fb.jpg',
      title: 'Local & Online Subtitles Picker',
      category: 'Media Studio',
      orientation: 'landscape',
      caption: 'Select embedded streams, import external .srt/.vtt/.ass subtitle files, or search subtitles directly.'
    }
  ];

  // Hero 3-phone showcase state
  const HERO_SLIDES = [
    { shotIndex: 0, label: 'Home Dashboard (AMOLED)' },
    { shotIndex: 13, label: 'Music Player Studio' },
    { shotIndex: 20, label: 'Matcha Latte Daylight' }
  ];
  let heroOrder = [1, 0, 2]; // [left, center, right] indices into HERO_SLIDES

  // Walkthrough chapters
  const CHAPTERS = [
    {
      shotIndex: 19,
      title: '01. Storage, Recursive Search & Archives',
      meta: 'ZIP · 7Z · TAR · XZ',
      body: 'Browse internal storage, SD cards, USB OTG, and /Android/obb. Search nested folders recursively with query highlighting, and inspect archives without extracting.'
    },
    {
      shotIndex: 13,
      title: '02. Built-In Music Studio & 5-Band DSP',
      meta: '10 Animated Bars · EQ',
      body: 'Play audio straight from any folder with swipe navigation, Normal Circle or Spinning Vinyl artwork, 10 animated progress bars, queue sheets, and a 5-band equalizer.'
    },
    {
      shotIndex: 24,
      title: '03. FFmpeg Video Player with ASS Subtitles',
      meta: 'NextLib · libass · PiP',
      body: 'Hardware-accelerated Media3 + FFmpeg video playback with instant seeking, multi-audio track switching, and styled ASS/SSA/SRT subtitle rendering.'
    },
    {
      shotIndex: 1,
      title: '04. Wi-Fi FTP Server & LAN Clients',
      meta: 'FTP · FTPS · SFTP · SMB3',
      body: 'Turn your phone into a sandboxed Wi-Fi FTP server for your PC, or scan your LAN to connect to FTP, FTPS, SFTP, and Windows/NAS SMB2/3 shares.'
    },
    {
      shotIndex: 15,
      title: '05. 12 Curated Themes & Keystore Vault',
      meta: 'AES-256-GCM · Auto-Update',
      body: 'Switch instantly across 12 Professional, Cute & Cozy, and Vibrant palettes in Light, Dark, or AMOLED—backed by Android Keystore encryption and native GitHub updates.'
    }
  ];

  // Utility helpers
  function hasAnimeLib() {
    return typeof window.anime === 'function';
  }

  function runAnime(params) {
    if (prefersReducedMotion || !hasAnimeLib()) {
      return null;
    }
    return window.anime(params);
  }

  function bindActivate(el, handler) {
    if (!el) return;
    el.addEventListener('click', handler);
    el.addEventListener('keydown', (e) => {
      if (e.key === 'Enter' || e.key === ' ') {
        e.preventDefault();
        handler(e);
      }
    });
  }

  function showToast(message) {
    const toast = document.getElementById('site-toast');
    if (!toast) return;
    toast.textContent = message;
    if (prefersReducedMotion || !hasAnime) {
      toast.style.opacity = '1';
      toast.style.transform = 'translateY(0)';
      clearTimeout(toast._timer);
      toast._timer = setTimeout(() => {
        toast.style.opacity = '0';
      }, 3000);
      return;
    }
    window.anime.remove(toast);
    window.anime({
      targets: toast,
      opacity: [0, 1],
      translateY: [16, 0],
      duration: 280,
      easing: 'easeOutExpo'
    });
    clearTimeout(toast._timer);
    toast._timer = setTimeout(() => {
      window.anime({
        targets: toast,
        opacity: 0,
        translateY: 12,
        duration: 240,
        easing: 'easeInQuad'
      });
    }, 3200);
  }

  // 1. Scroll progress rail
  function initScrollRail() {
    const fill = document.getElementById('scroll-rail-fill');
    if (!fill) return;
    const update = () => {
      const scrollable = document.documentElement.scrollHeight - window.innerHeight;
      const ratio = scrollable > 0 ? Math.min(1, Math.max(0, window.scrollY / scrollable)) : 0;
      fill.style.transform = `scaleX(${ratio.toFixed(4)})`;
    };
    window.addEventListener('scroll', update, { passive: true });
    update();
  }

  // 2. Theme switcher (Obsidian AMOLED / Matcha Light)
  function initThemeSwitch() {
    const saved = localStorage.getItem('openfile-site-theme');
    const initial = saved === 'light' ? 'light' : 'dark';
    const buttons = document.querySelectorAll('[data-theme-choice]');

    const applyTheme = (theme, animateStage = false) => {
      document.documentElement.setAttribute('data-theme', theme);
      localStorage.setItem('openfile-site-theme', theme);
      buttons.forEach((btn) => {
        btn.setAttribute('aria-pressed', String(btn.dataset.themeChoice === theme));
      });
      if (animateStage) {
        // Bring Matcha Light phone forward in Light theme, Home AMOLED in Dark theme
        bringHeroSlideToCenter(theme === 'light' ? 2 : 0);
      }
    };

    applyTheme(initial, false);
    buttons.forEach((btn) => {
      btn.addEventListener('click', () => {
        applyTheme(btn.dataset.themeChoice, true);
      });
    });
  }

  // 3. Ambient Hero Dot Matrix Canvas (lightweight, pointer-reactive)
  function initHeroCanvas() {
    const canvas = document.getElementById('hero-dot-canvas');
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    let width = 0;
    let height = 0;
    let mouse = { x: -999, y: -999 };
    let t = 0;
    let rafId = null;

    const resize = () => {
      const rect = canvas.parentElement.getBoundingClientRect();
      const dpr = Math.min(window.devicePixelRatio || 1, 2);
      width = rect.width;
      height = rect.height;
      canvas.width = Math.floor(width * dpr);
      canvas.height = Math.floor(height * dpr);
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    };

    const draw = () => {
      ctx.clearRect(0, 0, width, height);
      const isLight = document.documentElement.getAttribute('data-theme') === 'light';
      const baseColor = isLight ? 'rgba(17, 23, 19, 0.08)' : 'rgba(255, 255, 255, 0.075)';
      const accentColor = isLight ? 'rgba(47, 122, 38, 0.36)' : 'rgba(141, 209, 117, 0.42)';
      const gap = 36;
      const cols = Math.ceil(width / gap);
      const rows = Math.ceil(height / gap);

      for (let r = 0; r <= rows; r++) {
        for (let c = 0; c <= cols; c++) {
          const x = c * gap + 18;
          const y = r * gap + 18;
          const wave = Math.sin(c * 0.35 + t) * Math.cos(r * 0.35 + t * 0.7) * 2.2;
          const dx = x - mouse.x;
          const dy = y - mouse.y;
          const dist = Math.hypot(dx, dy);
          const near = dist < 140;
          const radius = near ? 1.4 + (1 - dist / 140) * 2.1 : 1.15;

          ctx.beginPath();
          ctx.arc(x, y + wave, radius, 0, Math.PI * 2);
          ctx.fillStyle = near ? accentColor : baseColor;
          ctx.fill();
        }
      }

      if (!prefersReducedMotion) {
        t += 0.018;
        rafId = requestAnimationFrame(draw);
      }
    };

    resize();
    window.addEventListener('resize', resize);
    const heroEl = document.getElementById('top');
    if (heroEl && !prefersReducedMotion) {
      heroEl.addEventListener('pointermove', (e) => {
        const rect = canvas.getBoundingClientRect();
        mouse.x = e.clientX - rect.left;
        mouse.y = e.clientY - rect.top;
      });
      heroEl.addEventListener('pointerleave', () => {
        mouse.x = -999;
        mouse.y = -999;
      });
    }

    document.addEventListener('visibilitychange', () => {
      if (document.hidden && rafId) {
        cancelAnimationFrame(rafId);
        rafId = null;
      } else if (!document.hidden && !prefersReducedMotion && !rafId) {
        rafId = requestAnimationFrame(draw);
      }
    });

    draw();
  }

  // 4. Hero 3-Phone Stage + Anime.js Choreographed Entrance
  function renderHeroSlots(animate = true) {
    const phones = document.querySelectorAll('.hero-phone');
    const dots = document.querySelectorAll('.stage-dots button');
    const captionEl = document.getElementById('hero-stage-label');
    const slotNames = ['left', 'center', 'right'];
    const isNarrow = window.innerWidth <= 768;

    const slotTransforms = {
      left: { translateX: isNarrow ? -96 : -148, translateY: 26, rotate: -8, scale: isNarrow ? 0.9 : 0.92, zIndex: 2 },
      center: { translateX: 0, translateY: 0, rotate: 0, scale: 1, zIndex: 4 },
      right: { translateX: isNarrow ? 96 : 148, translateY: 26, rotate: 8, scale: isNarrow ? 0.9 : 0.92, zIndex: 2 }
    };

    heroOrder.forEach((slideIdx, posIdx) => {
      const phone = phones[slideIdx];
      if (!phone) return;
      const slot = slotNames[posIdx];
      const cfg = slotTransforms[slot];
      phone.dataset.slot = slot;
      phone.style.zIndex = String(cfg.zIndex);

      if (animate && hasAnime && !prefersReducedMotion) {
        window.anime({
          targets: phone,
          translateX: cfg.translateX,
          translateY: cfg.translateY,
          rotate: cfg.rotate,
          scale: cfg.scale,
          duration: 620,
          easing: 'easeOutElastic(1, 0.85)'
        });
      } else {
        phone.style.transform = `translate3d(${cfg.translateX}px, ${cfg.translateY}px, 0) rotate(${cfg.rotate}deg) scale(${cfg.scale})`;
      }
    });

    const activeSlideIdx = heroOrder[1];
    if (captionEl) {
      captionEl.textContent = HERO_SLIDES[activeSlideIdx].label;
    }
    dots.forEach((dot, i) => {
      dot.setAttribute('aria-pressed', String(i === activeSlideIdx));
    });
  }

  function bringHeroSlideToCenter(slideIdx) {
    if (heroOrder[1] === slideIdx) return;
    const others = [0, 1, 2].filter((i) => i !== slideIdx);
    heroOrder = [others[0], slideIdx, others[1]];
    renderHeroSlots(true);
  }

  function initHeroEntrance() {
    const phones = document.querySelectorAll('.hero-phone');
    const dots = document.querySelectorAll('.stage-dots button');

    phones.forEach((phone, idx) => {
      bindActivate(phone, () => {
        if (heroOrder[1] === idx) {
          openLightbox(HERO_SLIDES[idx].shotIndex);
        } else {
          bringHeroSlideToCenter(idx);
        }
      });
    });

    dots.forEach((dot, idx) => {
      dot.addEventListener('click', () => bringHeroSlideToCenter(idx));
    });

    window.addEventListener('resize', () => renderHeroSlots(false));

    if (prefersReducedMotion || !hasAnime) {
      renderHeroSlots(false);
      return;
    }

    // Choreographed Hero Entrance Timeline
    const tl = window.anime.timeline({ easing: 'easeOutExpo' });
    tl.add({
      targets: '.hero-meta',
      opacity: [0, 1],
      translateY: [14, 0],
      duration: 500
    })
      .add(
        {
          targets: '.hero-title .word-inner',
          translateY: ['115%', '0%'],
          opacity: [0, 1],
          duration: 760,
          delay: window.anime.stagger(55)
        },
        '-=320'
      )
      .add(
        {
          targets: ['.hero-subtitle', '.hero-actions', '.hero-utility-row'],
          opacity: [0, 1],
          translateY: [18, 0],
          duration: 580,
          delay: window.anime.stagger(80)
        },
        '-=480'
      );

    // Fan phones out smoothly from center
    const isNarrow = window.innerWidth <= 768;
    const initialTargets = [
      { el: phones[heroOrder[1]], x: 0, y: 0, r: 0, s: 1, delay: 160 },
      { el: phones[heroOrder[0]], x: isNarrow ? -96 : -148, y: 26, r: -8, s: isNarrow ? 0.9 : 0.92, delay: 280 },
      { el: phones[heroOrder[2]], x: isNarrow ? 96 : 148, y: 26, r: 8, s: isNarrow ? 0.9 : 0.92, delay: 340 }
    ];

    initialTargets.forEach((item) => {
      if (!item.el) return;
      window.anime({
        targets: item.el,
        opacity: [0, 1],
        translateX: [0, item.x],
        translateY: [54, item.y],
        rotate: [0, item.r],
        scale: [0.84, item.s],
        duration: 850,
        delay: item.delay,
        easing: 'easeOutElastic(1, 0.85)'
      });
    });

    renderHeroSlots(false);
  }

  // 5. Scroll-Triggered Stagger Reveals & Metric Counters
  function initScrollReveals() {
    const revealEls = document.querySelectorAll('[data-reveal]');
    const counterEls = document.querySelectorAll('[data-count]');

    if (prefersReducedMotion || !hasAnime || typeof IntersectionObserver === 'undefined') {
      counterEls.forEach((el) => {
        el.textContent = el.dataset.final || el.dataset.count;
      });
      return;
    }

    const revealObserver = new IntersectionObserver(
      (entries, observer) => {
        const visible = entries.filter((e) => e.isIntersecting).map((e) => e.target);
        if (!visible.length) return;
        visible.forEach((el) => observer.unobserve(el));
        window.anime({
          targets: visible,
          opacity: [0.25, 1],
          translateY: [22, 0],
          duration: 620,
          delay: window.anime.stagger(65),
          easing: 'easeOutExpo'
        });
      },
      { threshold: 0.12, rootMargin: '0px 0px -40px 0px' }
    );

    revealEls.forEach((el) => revealObserver.observe(el));

    const counterObserver = new IntersectionObserver(
      (entries, observer) => {
        entries.forEach((entry) => {
          if (!entry.isIntersecting) return;
          const el = entry.target;
          observer.unobserve(el);
          const targetNum = parseFloat(el.dataset.count || '0');
          const prefix = el.dataset.prefix || '';
          const suffix = el.dataset.suffix || '';
          const decimals = parseInt(el.dataset.decimals || '0', 10);
          const obj = { val: 0 };

          window.anime({
            targets: obj,
            val: targetNum,
            duration: 1100,
            easing: 'easeOutExpo',
            update: () => {
              const formatted = decimals > 0 ? obj.val.toFixed(decimals) : Math.round(obj.val).toString();
              el.textContent = `${prefix}${formatted}${suffix}`;
            }
          });
        });
      },
      { threshold: 0.4 }
    );

    counterEls.forEach((el) => counterObserver.observe(el));
  }

  // 6. Interactive Feature Walkthrough
  function initWalkthrough() {
    const listEl = document.getElementById('chapter-list');
    const deviceEl = document.getElementById('stage-device');
    const imgEl = document.getElementById('stage-image');
    const titleEl = document.getElementById('stage-title');
    const descEl = document.getElementById('stage-desc');
    const openBtn = document.getElementById('stage-open-lightbox');
    if (!listEl || !deviceEl || !imgEl) return;

    let activeIdx = 0;

    const selectChapter = (idx, animate = true) => {
      activeIdx = idx;
      const chapter = CHAPTERS[idx];
      const shot = SCREENSHOTS[chapter.shotIndex];

      listEl.querySelectorAll('.chapter-btn').forEach((btn, i) => {
        btn.setAttribute('aria-selected', String(i === idx));
      });

      const applyShot = () => {
        imgEl.src = shot.file;
        imgEl.alt = shot.title;
        deviceEl.classList.toggle('is-landscape', shot.orientation === 'landscape');
        if (titleEl) titleEl.textContent = shot.title;
        if (descEl) descEl.textContent = shot.caption;
      };

      if (animate && hasAnime && !prefersReducedMotion) {
        window.anime({
          targets: deviceEl,
          opacity: [1, 0],
          scale: [1, 0.94],
          duration: 150,
          easing: 'easeInQuad',
          complete: () => {
            applyShot();
            window.anime({
              targets: deviceEl,
              opacity: [0, 1],
              scale: [0.94, 1],
              duration: 420,
              easing: 'easeOutBack'
            });
          }
        });
      } else {
        applyShot();
      }
    };

    listEl.innerHTML = CHAPTERS.map(
      (c, i) => `
      <button type="button" class="chapter-btn" role="tab" aria-selected="${i === 0}" data-chapter="${i}">
        <div class="chapter-btn__head">
          <span class="chapter-btn__title">${c.title}</span>
          <span class="chapter-btn__meta">${c.meta}</span>
        </div>
        <p class="chapter-btn__body">${c.body}</p>
      </button>
    `
    ).join('');

    listEl.querySelectorAll('.chapter-btn').forEach((btn) => {
      btn.addEventListener('click', () => selectChapter(Number(btn.dataset.chapter), true));
    });

    const openCurrent = () => openLightbox(CHAPTERS[activeIdx].shotIndex);
    bindActivate(deviceEl, openCurrent);
    if (openBtn) openBtn.addEventListener('click', openCurrent);

    selectChapter(0, false);
  }

  // 7. Interactive Music Progress Bar Playground (Anime.js + Live SVG Canvas)
  function initProgressLab() {
    const svg = document.getElementById('lab-svg');
    const playBtn = document.getElementById('lab-play-btn');
    const styleNameEl = document.getElementById('lab-style-name');
    const timeEl = document.getElementById('lab-time');
    const tabs = document.querySelectorAll('[data-lab-preset]');
    if (!svg || !playBtn) return;

    const PRESETS = {
      cat: { label: 'Kawaii Cat Walk · Paw-Print Trail & Ear Wiggle', accent: '#f472b6' },
      wave: { label: 'Liquid Squiggle · Flowing Sine Wave Ribbon', accent: '#8dd175' },
      star: { label: 'Starlight Hopper · Bouncing Pastel Star & Sparkles', accent: '#fbbf24' },
      eq: { label: 'Dancing Equalizer · Staggered Kinetic Bars', accent: '#60a5fa' }
    };

    let currentPreset = 'cat';
    let playing = !prefersReducedMotion;
    let progress = 0.42;
    let phase = 0;
    const totalSec = 168;

    const formatTime = (sec) => {
      const s = Math.floor(sec);
      return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
    };

    const updatePlayIcon = () => {
      playBtn.setAttribute('aria-label', playing ? 'Pause progress bar preview' : 'Play progress bar preview');
      playBtn.innerHTML = playing
        ? '<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><rect x="6" y="5" width="4" height="14" rx="1"/><rect x="14" y="5" width="4" height="14" rx="1"/></svg>'
        : '<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M8 5.14v14l11-7-11-7z"/></svg>';
    };

    const renderSvg = () => {
      const W = 640;
      const H = 54;
      const cy = 30;
      const px = 16 + progress * (W - 32);
      const accent = PRESETS[currentPreset].accent;
      let markup = '';

      if (currentPreset === 'wave') {
        const steps = 64;
        let activePath = '';
        for (let i = 0; i <= steps; i++) {
          const x = 16 + (px - 16) * (i / steps);
          const amp = playing ? 6.5 : 2.5;
          const y = cy + Math.sin(x * 0.055 - phase * 4.5) * amp;
          activePath += (i === 0 ? `M ${x.toFixed(1)} ${y.toFixed(1)}` : ` L ${x.toFixed(1)} ${y.toFixed(1)}`);
        }
        markup = `
          <line x1="${px.toFixed(1)}" y1="${cy}" x2="${W - 16}" y2="${cy}" stroke="rgba(255,255,255,0.16)" stroke-width="4" stroke-linecap="round"/>
          <path d="${activePath}" fill="none" stroke="${accent}" stroke-width="4.5" stroke-linecap="round"/>
          <circle cx="${px.toFixed(1)}" cy="${cy}" r="9" fill="${accent}" opacity="0.24"/>
          <circle cx="${px.toFixed(1)}" cy="${cy}" r="5.5" fill="#ffffff" stroke="${accent}" stroke-width="2.5"/>
        `;
      } else if (currentPreset === 'cat') {
        let paws = '';
        for (let x = 22; x < px - 14; x += 26) {
          const py = cy + (Math.floor(x / 26) % 2 === 0 ? -3 : 3);
          paws += `<circle cx="${x}" cy="${py}" r="2.2" fill="${accent}" opacity="0.7"/>`;
        }
        const bob = playing ? Math.sin(phase * 6) * 2.5 : 0;
        const catY = cy - 4 + bob;
        markup = `
          <line x1="16" y1="${cy}" x2="${W - 16}" y2="${cy}" stroke="rgba(255,255,255,0.14)" stroke-width="4" stroke-linecap="round"/>
          <line x1="16" y1="${cy}" x2="${px.toFixed(1)}" y2="${cy}" stroke="${accent}" stroke-width="4.5" stroke-linecap="round"/>
          ${paws}
          <g transform="translate(${px.toFixed(1)}, ${catY.toFixed(1)})">
            <polygon points="-9,-6 -11,-17 -2,-11" fill="${accent}"/>
            <polygon points="9,-6 11,-17 2,-11" fill="${accent}"/>
            <circle cx="0" cy="-2" r="10.5" fill="#fff5f9" stroke="${accent}" stroke-width="2"/>
            <circle cx="-3.6" cy="-3" r="1.4" fill="#18181b"/>
            <circle cx="3.6" cy="-3" r="1.4" fill="#18181b"/>
            <circle cx="0" cy="-0.4" r="1.1" fill="#ec4899"/>
          </g>
        `;
      } else if (currentPreset === 'star') {
        const hop = playing ? Math.abs(Math.sin(phase * 5.2)) * 9 : 0;
        const sy = cy - 3 - hop;
        markup = `
          <defs>
            <linearGradient id="starGrad" x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" stop-color="#f472b6"/>
              <stop offset="50%" stop-color="#fbbf24"/>
              <stop offset="100%" stop-color="#8dd175"/>
            </linearGradient>
          </defs>
          <line x1="16" y1="${cy}" x2="${W - 16}" y2="${cy}" stroke="rgba(255,255,255,0.14)" stroke-width="4" stroke-linecap="round"/>
          <line x1="16" y1="${cy}" x2="${px.toFixed(1)}" y2="${cy}" stroke="url(#starGrad)" stroke-width="5" stroke-linecap="round"/>
          <circle cx="${(px - 18).toFixed(1)}" cy="${(cy - 8).toFixed(1)}" r="2" fill="#fbbf24" opacity="0.7"/>
          <circle cx="${(px - 32).toFixed(1)}" cy="${(cy + 7).toFixed(1)}" r="1.6" fill="#f472b6" opacity="0.6"/>
          <g transform="translate(${px.toFixed(1)}, ${sy.toFixed(1)}) rotate(${(phase * 36) % 360})">
            <polygon points="0,-11 3.2,-3.6 11,-3.2 4.8,1.8 6.8,9.8 0,5.2 -6.8,9.8 -4.8,1.8 -11,-3.2 -3.2,-3.6" fill="#fbbf24" stroke="#ffffff" stroke-width="1.3"/>
          </g>
        `;
      } else {
        const bars = 46;
        const span = (W - 32) / bars;
        let rects = '';
        for (let i = 0; i < bars; i++) {
          const bx = 16 + i * span;
          const active = bx <= px;
          const dist = Math.abs(bx - px);
          const boost = Math.max(0, 1 - dist / 68);
          const waveH = playing ? (Math.sin(i * 0.65 + phase * 6) * 0.5 + 0.5) * 18 : 6;
          const bh = Math.max(6, 7 + waveH * (active ? 1 : 0.45) + boost * 13);
          const fill = active ? accent : 'rgba(255,255,255,0.18)';
          rects += `<rect x="${bx.toFixed(1)}" y="${(cy - bh / 2).toFixed(1)}" width="${Math.max(4, span - 4).toFixed(1)}" height="${bh.toFixed(1)}" rx="2.5" fill="${fill}"/>`;
        }
        markup = rects;
      }

      svg.innerHTML = markup;
      svg.setAttribute('aria-valuenow', String(Math.round(progress * 100)));
      if (timeEl) {
        timeEl.textContent = `${formatTime(progress * totalSec)} / ${formatTime(totalSec)}`;
      }
    };

    const selectPreset = (key) => {
      currentPreset = key;
      tabs.forEach((tab) => tab.setAttribute('aria-selected', String(tab.dataset.labPreset === key)));
      if (styleNameEl) styleNameEl.textContent = PRESETS[key].label;
      runAnime({
        targets: svg,
        scale: [0.97, 1],
        opacity: [0.65, 1],
        duration: 260,
        easing: 'easeOutQuad'
      });
      renderSvg();
    };

    tabs.forEach((tab) => {
      tab.addEventListener('click', () => selectPreset(tab.dataset.labPreset));
    });

    playBtn.addEventListener('click', () => {
      playing = !playing;
      updatePlayIcon();
      runAnime({ targets: playBtn, scale: [0.9, 1], duration: 220, easing: 'easeOutBack' });
      renderSvg();
    });

    const scrubAtEvent = (e) => {
      const rect = svg.getBoundingClientRect();
      const rel = (e.clientX - rect.left) / rect.width;
      progress = Math.min(0.98, Math.max(0.02, rel));
      renderSvg();
    };

    let dragging = false;
    svg.addEventListener('pointerdown', (e) => {
      dragging = true;
      svg.setPointerCapture(e.pointerId);
      scrubAtEvent(e);
    });
    svg.addEventListener('pointermove', (e) => {
      if (dragging) scrubAtEvent(e);
    });
    svg.addEventListener('pointerup', () => {
      dragging = false;
    });

    updatePlayIcon();
    selectPreset('cat');

    const tick = () => {
      if (playing && !document.hidden) {
        phase += 0.032;
        if (!dragging) {
          progress += 0.0009;
          if (progress > 0.98) progress = 0.04;
        }
        renderSvg();
      }
      requestAnimationFrame(tick);
    };
    requestAnimationFrame(tick);
  }

  // 8. Full 29-Screenshot Filterable Gallery + Lightbox
  let activeCategory = 'All';
  let currentLightboxIndex = 0;

  function renderGallery(animate = true) {
    const grid = document.getElementById('gallery-grid');
    const countEl = document.getElementById('gallery-count');
    if (!grid) return;

    const filtered = activeCategory === 'All'
      ? SCREENSHOTS
      : SCREENSHOTS.filter((s) => s.category === activeCategory);

    if (countEl) {
      countEl.textContent = `${filtered.length} of ${SCREENSHOTS.length} real screenshots`;
    }

    grid.innerHTML = filtered
      .map(
        (shot) => `
      <button type="button" class="shot-card ${shot.orientation === 'landscape' ? 'shot-card--landscape' : ''}" data-shot-index="${shot.id - 1}">
        <div class="shot-thumb">
          <img src="${shot.file}" alt="${shot.title} — OpenFile Android screenshot" width="${shot.orientation === 'landscape' ? 2400 : 1080}" height="${shot.orientation === 'landscape' ? 1080 : 2400}" loading="lazy" decoding="async" referrerpolicy="no-referrer">
        </div>
        <div class="shot-meta">
          <span class="shot-cat">${shot.category}</span>
          <span class="shot-title">${shot.title}</span>
          <span class="shot-caption">${shot.caption}</span>
        </div>
      </button>
    `
      )
      .join('');

    grid.querySelectorAll('.shot-card').forEach((card) => {
      card.addEventListener('click', () => openLightbox(Number(card.dataset.shotIndex)));
    });

    if (animate && hasAnime && !prefersReducedMotion) {
      window.anime({
        targets: grid.querySelectorAll('.shot-card'),
        opacity: [0, 1],
        translateY: [18, 0],
        duration: 460,
        delay: window.anime.stagger(28, { start: 20 }),
        easing: 'easeOutExpo'
      });
    }
  }

  function initGalleryFilters() {
    const filterButtons = document.querySelectorAll('[data-gallery-filter]');
    filterButtons.forEach((btn) => {
      btn.addEventListener('click', () => {
        activeCategory = btn.dataset.galleryFilter;
        filterButtons.forEach((b) => b.setAttribute('aria-pressed', String(b === btn)));
        renderGallery(true);
      });
    });
    renderGallery(false);
  }

  function openLightbox(shotIndex) {
    const modal = document.getElementById('lightbox');
    if (!modal) return;
    currentLightboxIndex = (shotIndex + SCREENSHOTS.length) % SCREENSHOTS.length;
    updateLightboxContent(false);
    modal.classList.add('is-open');
    document.body.style.overflow = 'hidden';

    runAnime({
      targets: '.lightbox-shell',
      opacity: [0, 1],
      scale: [0.94, 1],
      duration: 280,
      easing: 'easeOutExpo'
    });
  }

  function closeLightbox() {
    const modal = document.getElementById('lightbox');
    if (!modal || !modal.classList.contains('is-open')) return;
    modal.classList.remove('is-open');
    document.body.style.overflow = '';
  }

  function updateLightboxContent(animate = true) {
    const shot = SCREENSHOTS[currentLightboxIndex];
    const img = document.getElementById('lightbox-img');
    const counter = document.getElementById('lightbox-counter');
    const title = document.getElementById('lightbox-title');
    const caption = document.getElementById('lightbox-caption');
    const cat = document.getElementById('lightbox-cat');
    if (!img) return;

    const apply = () => {
      img.src = shot.file;
      img.alt = shot.title;
      if (counter) counter.textContent = `${String(shot.id).padStart(2, '0')} / ${SCREENSHOTS.length}`;
      if (cat) cat.textContent = shot.category;
      if (title) title.textContent = shot.title;
      if (caption) caption.textContent = shot.caption;
    };

    if (animate && hasAnime && !prefersReducedMotion) {
      window.anime({
        targets: img,
        opacity: [0.25, 1],
        scale: [0.97, 1],
        duration: 240,
        easing: 'easeOutQuad'
      });
    }
    apply();
  }

  function initLightboxControls() {
    const modal = document.getElementById('lightbox');
    const closeBtn = document.getElementById('lightbox-close');
    const prevBtn = document.getElementById('lightbox-prev');
    const nextBtn = document.getElementById('lightbox-next');
    if (!modal) return;

    const step = (delta) => {
      currentLightboxIndex = (currentLightboxIndex + delta + SCREENSHOTS.length) % SCREENSHOTS.length;
      updateLightboxContent(true);
    };

    closeBtn?.addEventListener('click', closeLightbox);
    prevBtn?.addEventListener('click', () => step(-1));
    nextBtn?.addEventListener('click', () => step(1));

    modal.addEventListener('click', (e) => {
      if (e.target === modal) closeLightbox();
    });

    document.addEventListener('keydown', (e) => {
      if (!modal.classList.contains('is-open')) return;
      if (e.key === 'Escape') closeLightbox();
      if (e.key === 'ArrowLeft') step(-1);
      if (e.key === 'ArrowRight') step(1);
    });

    // Touch swipe navigation inside lightbox
    let touchStartX = 0;
    modal.addEventListener('touchstart', (e) => {
      touchStartX = e.changedTouches[0].clientX;
    }, { passive: true });
    modal.addEventListener('touchend', (e) => {
      const dx = e.changedTouches[0].clientX - touchStartX;
      if (Math.abs(dx) > 48) {
        step(dx < 0 ? 1 : -1);
      }
    }, { passive: true });

    // Clickable bento preview images also open lightbox
    document.querySelectorAll('[data-open-shot]').forEach((el) => {
      bindActivate(el, () => openLightbox(Number(el.dataset.openShot)));
    });
  }

  // 9. Live GitHub Releases API + QR Code Generator
  function formatBytes(bytes) {
    if (!bytes || Number.isNaN(bytes)) return FALLBACK_SIZE;
    return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
  }

  function renderQrCode(url) {
    const target = document.getElementById('qr-target');
    if (!target) return;
    if (typeof window.qrcode === 'function') {
      try {
        const qr = window.qrcode(0, 'M');
        qr.addData(url);
        qr.make();
        target.innerHTML = qr.createSvgTag({ scalable: true, margin: 0 });
        return;
      } catch (_) {
        // Fallback below
      }
    }
    target.innerHTML = `
      <div style="text-align:center;color:#111713;font-size:12px;font-weight:600;padding:12px;">
        Open on Android:<br>github.com/sumon317/OpenFile/releases
      </div>
    `;
  }

  async function initGitHubReleases() {
    renderQrCode(LATEST_RELEASE_URL);

    const primaryLinks = document.querySelectorAll('[data-apk-download]');
    const versionEls = document.querySelectorAll('[data-latest-version]');
    const sizeEls = document.querySelectorAll('[data-latest-size]');
    const dateEl = document.getElementById('latest-release-date');
    const historyList = document.getElementById('release-history-list');

    primaryLinks.forEach((link) => {
      link.addEventListener('click', () => {
        showToast('Starting signed OpenFile APK download from GitHub Releases.');
      });
    });

    try {
      const response = await fetch(`https://api.github.com/repos/${REPO_OWNER}/${REPO_NAME}/releases?per_page=5`, {
        headers: { Accept: 'application/vnd.github+json' }
      });
      if (!response.ok) throw new Error(`HTTP ${response.status}`);
      const releases = await response.json();
      if (!Array.isArray(releases) || releases.length === 0) return;

      const latest = releases.find((r) => !r.draft) || releases[0];
      const apkAsset = (latest.assets || []).find(
        (a) => a.name.endsWith('.apk') && !a.name.toLowerCase().includes('debug')
      );

      const tag = latest.tag_name || FALLBACK_VERSION;
      const sizeText = apkAsset ? formatBytes(apkAsset.size) : FALLBACK_SIZE;
      const downloadUrl = apkAsset ? apkAsset.browser_download_url : (latest.html_url || LATEST_RELEASE_URL);
      const published = latest.published_at
        ? new Date(latest.published_at).toLocaleDateString('en-US', { year: 'numeric', month: 'short', day: 'numeric' })
        : 'Latest Release';

      versionEls.forEach((el) => {
        el.textContent = tag;
      });
      sizeEls.forEach((el) => {
        el.textContent = sizeText;
      });
      if (dateEl) {
        dateEl.textContent = `Published ${published}`;
      }
      primaryLinks.forEach((link) => {
        link.href = downloadUrl;
      });
      renderQrCode(downloadUrl);

      if (historyList) {
        const rows = releases.slice(0, 4).map((rel) => {
          const asset = (rel.assets || []).find(
            (a) => a.name.endsWith('.apk') && !a.name.toLowerCase().includes('debug')
          );
          const relDate = rel.published_at
            ? new Date(rel.published_at).toLocaleDateString('en-US', { month: 'short', day: 'numeric', year: 'numeric' })
            : '';
          const href = asset ? asset.browser_download_url : rel.html_url;
          const size = asset ? formatBytes(asset.size) : 'GitHub Release';
          return `
            <a class="release-row" href="${href}" target="_blank" rel="noopener noreferrer">
              <span><strong>${rel.tag_name}</strong> · ${relDate}</span>
              <span class="release-row-meta">${size} ↓</span>
            </a>
          `;
        });
        historyList.innerHTML = rows.join('');
      }
    } catch (_) {
      // Clean fallback already rendered in HTML so offline or rate-limited visitors still get working links
    }
  }

  // Boot everything cleanly once DOM is ready
  document.addEventListener('DOMContentLoaded', () => {
    initScrollRail();
    initThemeSwitch();
    initHeroCanvas();
    initHeroEntrance();
    initScrollReveals();
    initWalkthrough();
    initProgressLab();
    initGalleryFilters();
    initLightboxControls();
    initGitHubReleases();
  });
})();
