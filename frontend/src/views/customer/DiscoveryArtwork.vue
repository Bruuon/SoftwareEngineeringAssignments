<template>
  <svg
    class="discovery-art"
    viewBox="0 0 470 246"
    preserveAspectRatio="xMidYMid slice"
    aria-hidden="true"
    focusable="false"
  >
    <!-- A cut-paper pizza on a plate, drawn entirely from the site's four warm colours. -->
    <defs>
      <pattern id="napkin-stripes" patternUnits="userSpaceOnUse" width="11" height="11">
        <path d="M0 0V11" stroke="var(--on-espresso)" stroke-width="3" />
      </pattern>
      <g id="pizza-leaf" fill="var(--bg-espresso)">
        <path d="M0 0Q-11-11-25-4Q-17 8 0 0ZM1 0Q5-12 18-15Q20-1 1 0Z" />
      </g>
    </defs>
    <g transform="rotate(-19 275 150)">
      <rect x="110" y="-74" width="292" height="411" fill="var(--accent-terracotta)" />
      <rect x="119" y="-74" width="13" height="411" fill="url(#napkin-stripes)" />
      <rect x="379" y="-74" width="13" height="411" fill="url(#napkin-stripes)" />
    </g>
    <g transform="rotate(12 266 123)">
      <circle cx="266" cy="128" r="120" fill="var(--bg-espresso)" opacity=".35" />
      <circle cx="266" cy="123" r="120" fill="var(--on-espresso)" />
      <circle cx="266" cy="123" r="109" fill="none" stroke="var(--border-strong)" />
      <path
        d="M267 122L355 81A99 99 0 1 0 364 146Z"
        fill="var(--accent-amber)"
        stroke="var(--bg-espresso)"
        stroke-width="2"
        stroke-linejoin="round"
      />
      <path d="M261 122L347 82A88 88 0 1 0 354 142Z" fill="var(--accent-terracotta)" />
      <g fill="var(--on-espresso)">
        <path d="M213 55q17-8 24 4t-6 18q-17 8-25-3t7-19Z" />
        <path d="M288 60q13-6 17 9t-12 17q-16 4-17-7t12-19Z" />
        <path d="M193 124q2-18 20-13t14 19q-2 9-15 10t-19-16Z" />
        <path d="M247 156q19-9 24 5t-12 20q-17 3-20-9t8-16Z" />
        <path d="M298 158q5-14 18-10t7 17q-9 10-18 6t-7-13Z" />
      </g>
      <use href="#pizza-leaf" transform="translate(237 98) rotate(-21)" />
      <use href="#pizza-leaf" transform="translate(268 54) scale(.8) rotate(42)" />
      <use href="#pizza-leaf" transform="translate(215 159) rotate(65)" />
      <use href="#pizza-leaf" transform="translate(286 184) scale(.8)" />
      <g fill="var(--bg-espresso)">
        <circle cx="247" cy="74" r="2" />
        <circle cx="254" cy="68" r="1.6" />
        <circle cx="197" cy="93" r="2" />
        <circle cx="203" cy="89" r="1.4" />
        <circle cx="279" cy="147" r="2" />
        <circle cx="272" cy="152" r="1.4" />
        <circle cx="235" cy="191" r="2" />
        <circle cx="232" cy="184" r="1.4" />
      </g>
      <g transform="translate(13 -6)">
        <path
          d="M271 122L359 79Q377 108 368 144Z"
          fill="var(--accent-amber)"
          stroke="var(--bg-espresso)"
          stroke-width="2"
          stroke-linejoin="round"
        />
        <path d="M278 121L352 88Q364 110 358 139Z" fill="var(--accent-terracotta)" />
        <ellipse cx="333" cy="115" rx="12" ry="9" fill="var(--on-espresso)" />
        <use href="#pizza-leaf" transform="translate(319 105) scale(.5) rotate(-25)" />
      </g>
    </g>
  </svg>
</template>
