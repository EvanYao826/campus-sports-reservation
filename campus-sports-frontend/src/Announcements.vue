<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { ArrowRight, ChevronRight, Megaphone } from 'lucide-vue-next'
import { api, fail, localTime, useSession, venueImage } from './api'
import { type Announcement, categories, stamp } from './announcement'

const props=defineProps<{preview?:boolean}>()
const session=useSession()
const items=ref<Announcement[]>([]), selected=ref<Announcement>()
const category=ref(''), search=ref(''), open=ref(false), failed=ref(false), ready=ref(false)
const visible=computed(()=>props.preview?items.value.slice(0,3):items.value.filter(a=>
  (!category.value || a.category===category.value) && a.title.includes(search.value.trim())))
let request=0
async function load(){
  const id=++request
  try {
    const rows=await api<Announcement[]>('/announcements')
    if(id!==request) return
    items.value=rows
    failed.value=false
    if(selected.value && !rows.some(a=>a.id===selected.value?.id && a.revision===selected.value.revision)) open.value=false
  } catch { if(id===request) failed.value=true }
  finally {ready.value=true}
}
let detailRequest=0
async function show(id:number) {
  const ticket=++detailRequest
  try {
    const item=await api<Announcement>('/announcements/'+id)
    if(ticket===detailRequest){ selected.value=item; open.value=true }
  } catch(e) { fail(e); load() }
}
function refresh(){ if(!document.hidden) load() }
onMounted(()=>{load();document.addEventListener('visibilitychange',refresh)})
const timer=setInterval(refresh,30000)
const expiry=setInterval(()=>{
  const now=Date.now()+session.offset
  if(selected.value?.expiresAt && localTime(selected.value.expiresAt)<=now) open.value=false
  if(items.value.some(a=>a.expiresAt && localTime(a.expiresAt)<=now)) {
    items.value=items.value.filter(a=>!a.expiresAt || localTime(a.expiresAt)>now)
  }
},1000)
onUnmounted(()=>{clearInterval(timer);clearInterval(expiry);document.removeEventListener('visibilitychange',refresh)})
</script>
<template>
  <section v-if="!preview || (visible.length && !failed)" class="announcements">
    <div v-if="preview" class="section-title">
      <Megaphone :size="20"/><h2>校园公告</h2>
      <RouterLink to="/activities?scope=announcements">全部公告 <ArrowRight :size="16"/></RouterLink>
    </div>
    <div v-else class="filters">
      <select v-model="category" aria-label="公告分类" class="select">
        <option value="">全部分类</option><option v-for="c in categories" :key="c">{{c}}</option>
      </select>
      <input v-model="search" class="search" type="search" placeholder="搜索公告标题" aria-label="搜索公告标题">
    </div>
    <div v-if="failed" class="empty">公告加载失败<button @click="load">重新加载</button></div>
    <div v-else-if="!visible.length" class="empty">{{!ready?'正在加载…':category||search?'没有匹配的公告':'暂无公告'}}</div>
    <div v-else class="board">
      <button v-for="a in visible" :key="a.id" @click="show(a.id)">
        <img v-if="a.cover && !preview" :src="venueImage(a.cover)" alt="">
        <span><small>{{a.category}}</small><b v-if="a.pinned">置顶</b><strong>{{a.title}}</strong></span>
        <time>{{stamp(a.publishTime)}}</time><ChevronRight :size="16"/>
      </button>
    </div>
    <ElDialog v-model="open" class="dialog" align-center width="600px" :title="selected?.title">
      <template v-if="selected">
        <small>{{selected.category}} · {{stamp(selected.publishTime)}} 发布</small>
        <img class="cover" v-if="selected.cover" :src="venueImage(selected.cover)" alt="">
        <p class="body-text">{{selected.content}}</p>
      </template>
    </ElDialog>
  </section>
</template>
<style scoped>
.section-title a { margin-left:auto; color:var(--accent); font-size:14px; }
.filters { margin-bottom:16px; flex-wrap:wrap; }
.search { max-width:100%; }
.board { background:var(--panel); border:1px solid var(--line); border-radius:12px; padding:0 18px; }
.board button { width:100%; display:flex; gap:14px; padding:17px 0; text-align:left; white-space:normal; }
.board button + button { border-top:1px solid var(--line); }
button span { flex:1; overflow-wrap:anywhere; }
button:hover strong, b { color:var(--accent); }
button small,b { margin-right:10px; font-size:13px; }
button img { width:84px; border-radius:6px; }
time { color:var(--muted); font-size:13px; }
.cover { width:100%; margin-top:16px; border-radius:10px; }
.body-text { white-space:pre-wrap; line-height:1.85; margin-top:16px; overflow-wrap:anywhere; }
@media(max-width:640px) {
  .board button { flex-wrap:wrap; gap:8px; }
  strong { display:block; margin-top:4px; }
  time { width:100%; }
}
</style>
