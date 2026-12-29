<script setup lang="ts">
import { computed, nextTick, onUnmounted, ref } from 'vue'
import { useGroups } from '../hooks/useGroups'
import type { LinkGroup } from '../types/link'
import { formatCount } from '../utils/link-format'
import Icon from './Icon.vue'

const emit = defineEmits<{ viewLinks: [groupId: number]; expired: [] }>()

const {
  groups, loading, listError, reordering, busyIds, notice, noticeTone,
  reload, add, rename, remove, move,
} = useGroups(() => emit('expired'))

const name = ref('')
const creating = ref(false)
const formError = ref('')
const nameInput = ref<HTMLInputElement | null>(null)
const renameInput = ref<HTMLInputElement | null>(null)
const renameDialog = ref<HTMLDialogElement | null>(null)
const deleteDialog = ref<HTMLDialogElement | null>(null)
const groupToRename = ref<LinkGroup | null>(null)
const groupToDelete = ref<LinkGroup | null>(null)
const renameValue = ref('')
const renameError = ref('')

const initialLoading = computed(() => loading.value && groups.value.length === 0)
const renameBusy = computed(() => groupToRename.value ? busyIds.has(groupToRename.value.id) : false)
const deleteBusy = computed(() => groupToDelete.value ? busyIds.has(groupToDelete.value.id) : false)

function plusOne(index: number): string {
  return String(index + 1).padStart(2, '0')
}

async function submitCreate() {
  if (creating.value) return
  formError.value = ''
  const trimmed = name.value.trim()
  if (!trimmed) {
    formError.value = '请输入分组名称'
    nameInput.value?.focus()
    return
  }
  if (Array.from(trimmed).length > 32) {
    formError.value = '分组名称不能超过 32 个字符'
    return
  }
  creating.value = true
  try {
    if (await add(trimmed)) name.value = ''
  } finally {
    creating.value = false
  }
}

function focusCreate() {
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  nameInput.value?.focus({ preventScroll: true })
  nameInput.value?.scrollIntoView({ block: 'center', behavior: reduce ? 'auto' : 'smooth' })
}

function askRename(group: LinkGroup) {
  groupToRename.value = group
  renameValue.value = group.name
  renameError.value = ''
  void nextTick(() => {
    if (renameDialog.value && !renameDialog.value.open) renameDialog.value.showModal()
    renameInput.value?.focus()
    renameInput.value?.select()
  })
}

function closeRename() {
  if (renameBusy.value) return
  if (renameDialog.value?.open) renameDialog.value.close()
  else groupToRename.value = null
}

async function submitRename() {
  const group = groupToRename.value
  if (!group || renameBusy.value) return
  const trimmed = renameValue.value.trim()
  if (!trimmed) {
    renameError.value = '请输入分组名称'
    renameInput.value?.focus()
    return
  }
  if (Array.from(trimmed).length > 32) {
    renameError.value = '分组名称不能超过 32 个字符'
    return
  }
  if (trimmed === group.name) {
    closeRename()
    return
  }
  if (await rename(group.id, trimmed)) {
    if (renameDialog.value?.open) renameDialog.value.close()
  }
}

function askDelete(group: LinkGroup) {
  groupToDelete.value = group
  void nextTick(() => {
    if (deleteDialog.value && !deleteDialog.value.open) deleteDialog.value.showModal()
  })
}

function closeDelete() {
  if (deleteBusy.value) return
  if (deleteDialog.value?.open) deleteDialog.value.close()
  else groupToDelete.value = null
}

async function confirmDelete() {
  const group = groupToDelete.value
  if (!group || deleteBusy.value) return
  if (await remove(group.id) && deleteDialog.value?.open) deleteDialog.value.close()
}

function onDialogCancel(event: Event, busy: boolean) {
  if (busy) event.preventDefault()
}

onUnmounted(() => {
  if (renameDialog.value?.open) renameDialog.value.close()
  if (deleteDialog.value?.open) deleteDialog.value.close()
})
</script>

<template>
  <div class="groups-page">
    <header class="page-heading">
      <h1>分组</h1>
      <p>按项目、渠道或客户整理链接，让每一条短链都有归处。</p>
    </header>

    <section class="group-compose" aria-labelledby="group-create-title">
      <div class="compose-copy">
        <h2 id="group-create-title">新建分组</h2>
        <p>先给同类链接一个共同的名字，稍后在短链接里选择归属。</p>
      </div>
      <form class="group-form" novalidate @submit.prevent="submitCreate">
        <div class="field">
          <label for="group-name">分组名称</label>
          <div class="control">
            <Icon name="folder" :size="19" />
            <input
              id="group-name"
              ref="nameInput"
              v-model="name"
              name="groupName"
              type="text"
              maxlength="32"
              autocomplete="off"
              placeholder="例如 市场活动、客户交付"
              aria-describedby="group-name-hint"
              @input="formError = ''"
            >
          </div>
        </div>
        <button class="primary-button create-group-button" type="submit" :disabled="creating">
          <span v-if="creating" class="spinner" aria-hidden="true"></span>
          <span>{{ creating ? '正在创建…' : '创建分组' }}</span>
          <Icon v-if="!creating" name="arrow" :size="18" />
        </button>
      </form>
      <p id="group-name-hint" class="compose-hint">最多 32 个字符；同一账号下分组名称不能重复。</p>
      <p v-if="formError" class="compose-error" role="alert">
        <Icon name="alert" :size="17" />{{ formError }}
      </p>
    </section>

    <section class="groups-section" aria-labelledby="groups-list-title">
      <div class="section-top">
        <div class="section-title-group">
          <h2 id="groups-list-title">我的分组</h2>
          <span v-if="groups.length" class="section-total">共 {{ formatCount(groups.length) }} 组</span>
        </div>
        <p class="order-hint"><Icon name="sliders" :size="16" /> 调整顺序后，创建短链时的分组选项同步更新</p>
      </div>

      <div v-if="initialLoading" class="skeleton-sheet" role="status" aria-label="正在加载分组列表">
        <span class="sr-only">正在加载分组列表…</span>
        <div v-for="index in 3" :key="index" class="skeleton-row" aria-hidden="true">
          <span class="skeleton skeleton-badge"></span>
          <div class="skeleton-main">
            <span class="skeleton skeleton-title"></span>
            <span class="skeleton skeleton-sub"></span>
          </div>
          <span class="skeleton skeleton-action"></span>
        </div>
      </div>

      <div v-else-if="listError && !groups.length" class="list-state" role="alert">
        <div class="state-icon state-icon-error"><Icon name="alert" :size="28" /></div>
        <h3>分组列表没有加载出来</h3>
        <p>{{ listError }}</p>
        <button class="secondary-button" type="button" @click="reload">
          <Icon name="refresh" :size="17" /> 重新加载
        </button>
      </div>

      <div v-else-if="!groups.length" class="list-state">
        <div class="state-icon"><Icon name="folder" :size="29" /></div>
        <h3>还没有分组</h3>
        <p>从上面的名称栏开始创建第一个分组，把相似的短链接放在一起。</p>
        <button class="secondary-button" type="button" @click="focusCreate">
          填写分组名称 <Icon name="arrow" :size="17" />
        </button>
      </div>

      <template v-else>
        <div v-if="listError" class="inline-alert" role="alert">
          <Icon name="alert" :size="18" />
          <p>{{ listError }}</p>
          <button class="text-action" type="button" @click="reload">再试一次</button>
        </div>
        <div class="group-sheet" :aria-busy="loading || reordering">
          <ol class="group-list" aria-label="分组列表，可调整顺序">
            <li v-for="(group, index) in groups" :key="group.id" class="group-row">
              <span class="group-rank" aria-hidden="true">{{ plusOne(index) }}</span>
              <div class="group-identity">
                <span class="group-icon" aria-hidden="true"><Icon name="folder" :size="20" /></span>
                <div class="group-text">
                  <h3 :title="group.name">{{ group.name }}</h3>
                  <p class="group-count" :class="{ empty: !group.linkCount }">
                    {{ group.linkCount ? `${formatCount(group.linkCount)} 条短链接` : '还没有短链接' }}
                  </p>
                </div>
              </div>
              <div class="group-actions">
                <div class="order-buttons" role="group" :aria-label="`调整 ${group.name} 的顺序`">
                  <button class="icon-button" type="button" :disabled="reordering || index === 0"
                    :aria-label="`上移分组 ${group.name}`" title="上移" @click="move(group.id, -1)">
                    <Icon name="up" :size="17" />
                  </button>
                  <button class="icon-button" type="button" :disabled="reordering || index === groups.length - 1"
                    :aria-label="`下移分组 ${group.name}`" title="下移" @click="move(group.id, 1)">
                    <Icon name="down" :size="17" />
                  </button>
                </div>
                <button class="secondary-button view-links-button" type="button"
                  :aria-label="`查看分组 ${group.name} 中的短链接`" @click="emit('viewLinks', group.id)">
                  查看链接 <Icon name="chevron-right" :size="16" />
                </button>
                <button class="text-button" type="button" :disabled="busyIds.has(group.id)"
                  :aria-label="`重命名分组 ${group.name}`" @click="askRename(group)">重命名</button>
                <button class="icon-button danger-icon" type="button" :disabled="busyIds.has(group.id)"
                  :aria-label="`删除分组 ${group.name}`" title="删除分组" @click="askDelete(group)">
                  <Icon name="trash" :size="18" />
                </button>
              </div>
            </li>
          </ol>
        </div>
      </template>
    </section>

    <Transition name="toast">
      <div v-if="notice" class="toast" :class="`toast-${noticeTone}`"
        :role="noticeTone === 'error' ? 'alert' : 'status'" :aria-live="noticeTone === 'error' ? 'assertive' : 'polite'">
        <Icon :name="noticeTone === 'error' ? 'alert' : 'check'" :size="18" />
        <span>{{ notice }}</span>
      </div>
    </Transition>

    <dialog ref="renameDialog" class="confirm-dialog" aria-labelledby="rename-group-title"
      @close="groupToRename = null" @cancel="onDialogCancel($event, renameBusy)" @click.self="closeRename">
      <template v-if="groupToRename">
        <div class="dialog-icon neutral"><Icon name="folder" :size="23" /></div>
        <h2 id="rename-group-title">重命名分组</h2>
        <p>修改只会影响分组的显示名称，组内的短链接保持不变。</p>
        <form class="rename-form" novalidate @submit.prevent="submitRename">
          <label for="rename-group-value">新的分组名称</label>
          <input id="rename-group-value" ref="renameInput" v-model="renameValue" class="dialog-input"
            type="text" maxlength="32" autocomplete="off" aria-describedby="rename-error"
            :aria-invalid="renameError ? 'true' : undefined" @input="renameError = ''">
          <p v-if="renameError" id="rename-error" class="dialog-field-error" role="alert">{{ renameError }}</p>
          <div class="dialog-actions">
            <button class="secondary-button" type="button" :disabled="renameBusy" @click="closeRename">取消</button>
            <button class="primary-button" type="submit" :disabled="renameBusy">
              <span v-if="renameBusy" class="spinner" aria-hidden="true"></span>
              {{ renameBusy ? '正在保存…' : '保存名称' }}
            </button>
          </div>
        </form>
      </template>
    </dialog>

    <dialog ref="deleteDialog" class="confirm-dialog" aria-labelledby="delete-group-title" aria-describedby="delete-group-desc"
      @close="groupToDelete = null" @cancel="onDialogCancel($event, deleteBusy)" @click.self="closeDelete">
      <template v-if="groupToDelete">
        <div class="dialog-icon"><Icon name="trash" :size="23" /></div>
        <h2 id="delete-group-title">删除分组「{{ groupToDelete.name }}」？</h2>
        <p id="delete-group-desc">组内的 {{ formatCount(groupToDelete.linkCount) }} 条短链接会保留并移到未分组，访问与恢复不受影响。</p>
        <div class="dialog-actions">
          <button class="secondary-button" type="button" autofocus :disabled="deleteBusy" @click="closeDelete">保留分组</button>
          <button class="danger-button" type="button" :disabled="deleteBusy" @click="confirmDelete">
            <span v-if="deleteBusy" class="spinner spinner-small" aria-hidden="true"></span>
            {{ deleteBusy ? '正在删除…' : '确认删除' }}
          </button>
        </div>
      </template>
    </dialog>
  </div>
</template>

<style scoped>
.groups-page { display: grid; grid-template-columns: minmax(0, 1fr); gap: 24px; min-width: 0; }
.page-heading h1 { margin: 0; color: var(--ink); font-size: clamp(28px, 3.2vw, 34px); font-weight: 680; line-height: 1.18; letter-spacing: -0.04em; }
.page-heading p { margin: 6px 0 0; color: var(--ink-2); font-size: 14px; line-height: 1.6; }

.group-compose { min-width: 0; max-width: 100%; padding: clamp(20px, 2.3vw, 26px); background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-card); box-shadow: 0 22px 42px -38px rgb(16 43 38 / 0.42); }
.compose-copy h2, .section-top h2 { margin: 0; color: var(--ink); font-size: 18px; font-weight: 680; line-height: 1.35; letter-spacing: -0.02em; }
.compose-copy p { margin: 4px 0 0; color: var(--ink-2); font-size: 13px; line-height: 1.55; }
.group-form { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: end; gap: 11px; min-width: 0; margin-top: 16px; }
.field { display: grid; grid-template-columns: minmax(0, 1fr); gap: 6px; min-width: 0; }
.field label, .rename-form label { display: flex; align-items: baseline; gap: 7px; color: var(--ink); font-size: 13px; font-weight: 630; line-height: 1.35; }
.control { display: flex; align-items: center; gap: 3px; min-width: 0; max-width: 100%; min-height: 48px; padding-left: 14px; color: var(--ink-2); background: #fff; border: 1px solid #bdcbc4; border-radius: 10px; transition: border-color 150ms ease, box-shadow 150ms ease; }
.control:focus-within { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }
.control > svg { flex: none; }
.control input { width: 100%; min-width: 0; min-height: 46px; padding: 0 12px 0 8px; color: var(--ink); font: inherit; font-size: 16px; background: transparent; border: 0; border-radius: inherit; outline: none; }
.create-group-button { min-height: 48px; padding-inline: 20px 16px; white-space: nowrap; }
.compose-hint { margin: 9px 0 0; color: var(--muted); font-size: 12px; line-height: 1.55; }
.compose-error { display: flex; align-items: flex-start; gap: 8px; margin: 9px 0 0; color: #8a2a20; font-size: 13px; font-weight: 530; line-height: 1.55; }
.compose-error :deep(svg) { flex: none; margin-top: 1px; }

.groups-section { display: grid; grid-template-columns: minmax(0, 1fr); gap: 14px; min-width: 0; }
.section-top { display: flex; align-items: center; justify-content: space-between; gap: 12px 20px; flex-wrap: wrap; min-width: 0; }
.section-title-group { display: flex; align-items: baseline; gap: 10px; }
.section-total { color: var(--muted); font-size: 13px; }
.order-hint { display: inline-flex; align-items: center; gap: 6px; margin: 0; color: var(--muted); font-size: 12px; line-height: 1.5; }

.skeleton-sheet, .group-sheet { min-width: 0; max-width: 100%; overflow: hidden; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.skeleton-row { display: flex; align-items: center; gap: 16px; min-height: 84px; padding: 18px 22px; border-bottom: 1px solid var(--line-soft); }
.skeleton-row:last-child { border-bottom: 0; }
.skeleton { display: block; background: #e7ede6; border-radius: 6px; animation: skeleton-pulse 1.4s ease-in-out infinite; }
.skeleton-badge { flex: none; width: 26px; height: 12px; }
.skeleton-main { display: grid; flex: 1; gap: 9px; }
.skeleton-title { width: min(45%, 220px); height: 15px; }
.skeleton-sub { width: min(28%, 140px); height: 10px; }
.skeleton-action { flex: none; width: 116px; height: 30px; }

.list-state { display: flex; flex-direction: column; align-items: center; min-width: 0; max-width: 100%; padding: 48px 24px 52px; text-align: center; background: var(--paper); border: 1px solid var(--line); border-radius: var(--radius-sheet); }
.state-icon { display: inline-grid; place-items: center; width: 60px; height: 60px; margin-bottom: 17px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 17px; }
.state-icon-error { color: #8f382a; background: #fff0eb; border-color: #f0d2c7; }
.list-state h3 { max-width: 100%; margin: 0; color: var(--ink); font-size: 18px; font-weight: 660; letter-spacing: -0.02em; overflow-wrap: anywhere; }
.list-state p { max-width: 380px; margin: 8px 0 21px; color: var(--ink-2); font-size: 14px; line-height: 1.7; }
.inline-alert { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; padding: 10px 13px; color: #7e231c; font-size: 13px; line-height: 1.55; background: #fff4ef; border: 1px solid #f0c7b9; border-radius: 9px; }
.inline-alert p { flex: 1; margin: 0; }
.text-action { min-height: 32px; padding: 0 4px; color: #7e231c; font: inherit; font-size: 13px; font-weight: 640; text-decoration: underline; text-underline-offset: 3px; background: transparent; border: 0; border-radius: 5px; cursor: pointer; }

.group-list { margin: 0; padding: 0; list-style: none; }
.group-row { display: flex; align-items: center; gap: 14px; min-width: 0; padding: 16px 17px 16px 21px; border-bottom: 1px solid var(--line-soft); }
.group-row:last-child { border-bottom: 0; }
.group-rank { flex: none; width: 25px; color: var(--muted); font-size: 11px; font-variant-numeric: tabular-nums; font-weight: 600; letter-spacing: 0.04em; }
.group-identity { display: flex; align-items: center; gap: 12px; flex: 1; min-width: 0; }
.group-icon { display: inline-grid; place-items: center; flex: none; width: 39px; height: 39px; color: var(--pine-700); background: var(--sage-soft); border: 1px solid #d1e0d6; border-radius: 10px; }
.group-text { flex: 1; min-width: 0; }
.group-text h3 { margin: 0; overflow: hidden; color: var(--ink); font-size: 15px; font-weight: 660; line-height: 1.4; text-overflow: ellipsis; white-space: nowrap; }
.group-count {
  display: inline-block;
  margin: 4px 0 0;
  padding: 1px 7px;
  color: var(--pine-800);
  font-size: 11px;
  font-variant-numeric: tabular-nums;
  font-weight: 580;
  line-height: 1.5;
  background: var(--sage-soft);
  border-radius: 5px;
}
.group-count.empty { color: var(--muted); background: #eff2ed; }
.group-actions { display: flex; align-items: center; justify-content: flex-end; gap: 6px; }
.order-buttons { display: flex; gap: 1px; margin-right: 3px; }
.order-buttons .icon-button { width: 34px; height: 34px; }
.view-links-button { min-height: 36px; padding-inline: 11px; }
.group-actions .text-button { min-height: 36px; }
.group-actions .danger-icon { width: 36px; height: 36px; color: #8c3428; }
.group-actions .danger-icon:hover:not(:disabled) { background: #fff0eb; }
.group-actions .icon-button:disabled, .group-actions .text-button:disabled { opacity: 0.35; cursor: not-allowed; }

.toast { position: fixed; z-index: 90; left: 50%; bottom: 26px; display: inline-flex; align-items: center; gap: 9px; max-width: min(440px, calc(100vw - 32px)); padding: 11px 15px; color: #f5f8ef; font-size: 13px; font-weight: 560; line-height: 1.45; background: var(--pine-900); border: 1px solid rgb(255 255 255 / 0.11); border-radius: 10px; box-shadow: 0 15px 30px -12px rgb(12 33 28 / 0.45); transform: translateX(-50%); }
.toast :deep(svg) { flex: none; color: var(--lime); }
.toast-error { background: #74291f; }
.toast-error :deep(svg) { color: #ffd4c3; }
.toast-enter-active, .toast-leave-active { transition: opacity 160ms ease, transform 160ms ease; }
.toast-enter-from, .toast-leave-to { opacity: 0; transform: translate(-50%, 8px); }

.confirm-dialog { width: min(calc(100% - 32px), 438px); margin: auto; padding: 28px 27px 23px; color: var(--ink); background: var(--paper); border: 1px solid var(--line); border-radius: 16px; box-shadow: 0 26px 70px -20px rgb(9 28 23 / 0.45); }
.confirm-dialog::backdrop { background: rgb(7 24 20 / 0.54); backdrop-filter: blur(3px); }
.dialog-icon { display: inline-grid; place-items: center; width: 46px; height: 46px; margin-bottom: 17px; color: #8c3428; background: #fff0ea; border: 1px solid #f1d3c9; border-radius: 13px; }
.dialog-icon.neutral { color: var(--pine-700); background: var(--sage-soft); border-color: #d1e0d6; }
.confirm-dialog h2 { margin: 0; color: var(--ink); font-size: 21px; font-weight: 680; letter-spacing: -0.025em; overflow-wrap: anywhere; }
.confirm-dialog > p { margin: 10px 0 19px; color: var(--ink-2); font-size: 14px; line-height: 1.72; }
.rename-form { display: grid; grid-template-columns: minmax(0, 1fr); gap: 8px; min-width: 0; }
.dialog-input { width: 100%; min-width: 0; min-height: 46px; padding: 0 12px; color: var(--ink); font: inherit; font-size: 16px; background: #fff; border: 1px solid #bdcbc4; border-radius: 9px; outline: none; }
.dialog-input:focus { border-color: var(--pine-700); box-shadow: 0 0 0 3px rgb(26 84 71 / 0.14); }
.dialog-field-error { margin: 0; color: #8a2a20; font-size: 12px; line-height: 1.5; }
.dialog-actions { display: flex; justify-content: flex-end; flex-wrap: wrap; gap: 9px; margin-top: 24px; }
.dialog-actions .secondary-button, .dialog-actions .danger-button, .dialog-actions .primary-button { min-height: 41px; padding-inline: 16px; }

@media (max-width: 1020px) {
  .group-row { flex-wrap: wrap; gap: 12px 10px; }
  .group-identity { flex-basis: calc(100% - 42px); }
  .group-actions { width: 100%; justify-content: flex-end; padding-left: 35px; }
}
@media (max-width: 900px) {
  .order-hint { display: none; }
  .order-buttons .icon-button { width: 44px; height: 44px; }
  .view-links-button, .group-actions .text-button, .group-actions .danger-icon { min-height: 44px; height: 44px; }
  .group-actions .danger-icon { width: 44px; }
  .text-action { min-height: 44px; }
  .dialog-actions .secondary-button, .dialog-actions .danger-button, .dialog-actions .primary-button { min-height: 44px; }
}
@media (max-width: 760px) {
  .groups-page { gap: 18px; }
  .page-heading p { display: none; }
  .compose-copy p { display: none; }
  .group-compose { padding: 16px 15px 15px; }
  .group-form { grid-template-columns: minmax(0, 1fr); margin-top: 12px; }
  .create-group-button { width: 100%; }
  .toast { bottom: calc(82px + env(safe-area-inset-bottom)); }
}
@media (max-width: 520px) {
  .page-heading h1 { font-size: 24px; }
  .group-row { padding: 14px 12px 12px; }
  .group-rank { width: 22px; }
  .group-text h3 {
    display: -webkit-box;
    white-space: normal;
    overflow-wrap: anywhere;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
  }
  .group-actions { justify-content: flex-start; flex-wrap: wrap; padding-left: 0; gap: 4px; }
  .group-actions .view-links-button { flex: 1; }
  .group-identity { flex-basis: calc(100% - 32px); }
  .list-state { padding: 34px 16px 38px; }
  .confirm-dialog { padding: 24px 21px 20px; }
  .dialog-actions { margin-top: 21px; }
}
@media (prefers-reduced-motion: reduce) {
  .skeleton, .spinner { animation: none; }
  .skeleton { opacity: 0.6; }
}
</style>
