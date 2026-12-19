<script setup lang="ts">
import SeaBreeze from './SeaBreeze.vue';
import { ref } from 'vue';
import { author, welcome } from './edition';
const cover = ref<HTMLDialogElement>();
</script>
<template>
  <main class="welcome">
    <SeaBreeze />
    <section>
      <img class="portrait" :src="author.avatar" alt="" />
      <h1>
        {{ welcome.hello }}<strong>{{ author.name }}</strong>
      </h1>
      <p>
        {{ welcome.start
        }}<span><em>{{ welcome.focus }}</em>{{ welcome.end }}</span>
      </p>
      <div class="links">
        <a :href="author.github"><svg viewBox="0 0 24 24" aria-hidden="true">
          <path
            d="M8 20v-3c-4 1-4-2-6-2m14 5v-3c0-1 0-2-1-2 4-1 6-3 6-6 0-2-1-3-2-4 .2-1 0-2-.4-3-2 .2-3 1-4 1.5a11 11 0 0 0-5.2 0C8 2.7 7 2.2 5.4 2 5 3 4.8 4 5 5 4 6 3 7 3 9c0 3 2 5 6 6-1 0-1 1-1 2"
          />
        </svg>
          GitHub</a>
        <button @click="cover?.showModal()">
          <img src="/hill.png" alt="" />{{ welcome.sea }}
          <svg viewBox="0 0 24 24" aria-hidden="true"><path d="M5 19 19 5M6 5h13v13" /></svg>
        </button>
      </div>
    </section>
    <dialog ref="cover" :aria-label="welcome.sea" @click="cover?.close()">
      <img src="/hill.png" alt="山坡尽头，海湾和自行车" />
      <button autofocus>{{ welcome.close }} ×</button>
    </dialog>
  </main>
</template>
<style scoped>
.welcome {
  min-height: calc(100svh - 156px);
  display: grid;
  place-items: center;
  text-align: center;
  padding: 60px 20px 11vh;
}
.portrait {
  width: 90px;
  margin: 0 auto 30px;
}
h1 {
  font:
    400 clamp(22px, 2.2vw, 32px) / 1.5 system-ui,
    sans-serif;
  letter-spacing: -0.03em;
}
strong {
  font: 600 1.13em Georgia;
  color: var(--accent);
  letter-spacing: -0.035em;
}
p {
  font: normal clamp(26px, 3.2vw, 46px) / 1.65 var(--title);
  color: var(--ink);
  letter-spacing: 0.022em;
  margin-top: 6px;
  text-wrap: balance;
}
span {
  display: inline-block;
}
em {
  font-style: normal;
  text-decoration: underline;
  text-decoration-color: #e6ae65;
  text-underline-offset: 0.18em;
  text-decoration-thickness: 2px;
}
.links,
.links a,
.links button {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
}
.links {
  margin-top: clamp(54px, 10vh, 105px);
  gap: 26px;
  color: var(--muted);
  font-size: 14px;
}
.links img {
  width: 47px;
  height: 29px;
  border-radius: 3px;
}
.links button svg {
  width: 14px;
}
dialog {
  width: 100vw;
  height: 100dvh;
  max-width: none;
  max-height: none;
  padding: 0;
  border: 0;
  background: var(--paper);
}
dialog img {
  width: 100%;
  height: 100%;
  object-position: 65% center;
}
dialog button {
  position: absolute;
  top: 24px;
  right: 24px;
  background: var(--paper);
  color: var(--ink);
  padding: 0 16px;
}
@media (max-width: 700px) {
  .portrait {
    width: 76px;
    margin-bottom: 24px;
  }
  p {
    font-size: clamp(23px, 6.6vw, 32px);
    max-width: 13em;
    margin: 16px auto 0;
  }
  .welcome {
    padding-bottom: 9vh;
  }
}
</style>
