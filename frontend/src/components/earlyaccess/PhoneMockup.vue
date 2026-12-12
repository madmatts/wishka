<template>
  <!-- Decorative phone frame (design P3b desktop). Purely visual: the caller hides it from assistive technology. -->
  <div
    class="pointer-events-none h-[640px] w-[320px] -rotate-3 rounded-[48px] bg-neutral-900 p-3 shadow-lg select-none"
  >
    <div class="relative size-full overflow-hidden rounded-[36px] bg-canvas">
      <div class="mx-auto mt-2.5 mb-1.5 h-[22px] w-24 rounded-full bg-neutral-900"></div>
      <div class="px-3 pt-1 pb-3">
        <slot />
      </div>
      <div
        class="absolute inset-x-0 bottom-0 h-[72px] bg-linear-to-b from-transparent to-canvas"
      ></div>
    </div>
  </div>
</template>
