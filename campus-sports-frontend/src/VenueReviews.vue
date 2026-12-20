<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElDialog } from 'element-plus'
import { api, fail, type Venue } from './api'

interface Result {
  distribution:{rating:number;total:number}[]
  items:{rating:number;content:string;day:string}[]
}
const props=defineProps<{venue:Venue; managed?:boolean}>()
defineEmits<{close:[]}>()
const data=ref<Result>(), visible=ref(true), busy=ref(false), page=ref(1), filter=ref(0), failed=ref(false)
const counts=computed(()=>Object.fromEntries((data.value?.distribution||[]).map(r=>[r.rating,r.total])))
const total=computed(()=>Object.values(counts.value).reduce((sum,n)=>sum+n,0))
const average=computed(()=>((data.value?.distribution||[]).reduce((sum,r)=>sum+r.rating*r.total,0)/total.value).toFixed(1))
const pages=computed(()=>Math.ceil((filter.value?counts.value[filter.value]:total.value)/10))
async function load(rating=0,target=1) {
  if (busy.value) return
  busy.value=true
  failed.value=false
  try {
    data.value=await api<Result>((props.managed?'/admin':'')+'/venues/'+props.venue.id+'/reviews?rating='+rating+'&page='+target)
    page.value=target
    filter.value=rating
  } catch(e) { failed.value=true; data.value=undefined; fail(e) }
  finally { busy.value=false }
}
onMounted(()=>load())
</script>
<template>
  <ElDialog v-model="visible" title="场地评价" width="510px" class="dialog" align-center @closed="$emit('close')">
    <h3>{{venue.name}}</h3>
    <small>{{managed?'含提交给场馆的反馈和公开评价':'仅展示自愿匿名公开的评价'}}</small>
    <div v-if="!total" class="empty">{{failed?'评价加载失败':busy?'正在加载…':'暂无评价'}}
      <button v-if="failed" @click="load()">重试</button>
    </div>
    <template v-else>
      <div class="summary">
        <button :disabled="busy" :aria-pressed="filter===0" @click="load()">
          <strong>{{average}}</strong>全部 {{total}} 条
        </button>
        <div>
          <button v-for="n in [5,4,3,2,1]" :key="n" class="bar" :aria-pressed="n===filter"
            :disabled="!counts[n] || busy" @click="load(n===filter?0:n)">
            {{n}} 星 <span><i :style="{width:100*(counts[n]||0)/total+'%'}"/></span>{{counts[n]||0}}
          </button>
        </div>
      </div>
      <article v-for="(r,i) in data?.items" :key="i">
        <div><b :aria-label="r.rating+' 星'">{{'★'.repeat(r.rating)}}{{'☆'.repeat(5-r.rating)}}</b><small>{{r.day}}</small></div>
        <p>{{r.content || '仅评分'}}</p>
      </article>
      <div v-if="pages>1" class="record-footer">
        <button :disabled="busy || page===1" @click="load(filter,page-1)">上一页</button>
        <span>{{page}} / {{pages}}</span>
        <button :disabled="busy || page>=pages" @click="load(filter,page+1)">下一页</button>
      </div>
    </template>
  </ElDialog>
</template>
<style scoped>
.summary { display:grid; grid-template-columns:minmax(78px,1fr) 2fr; gap:8px; margin:14px 0; background:var(--soft); padding:10px; border-radius:10px; }
.summary>button { display:flex; flex-direction:column; gap:3px; align-items:center; justify-content:center; }
.summary button { font-size:13px; color:var(--muted); }
.summary button[aria-pressed=true] { color:var(--accent); font-weight:700; }
strong { display:block; font-size:32px; color:var(--text); }
.bar { display:grid; grid-template-columns:32px 1fr 35px; gap:6px; align-items:center; width:100%; height:27px; }
.bar span,.bar i { background:#e0e5ea; border-radius:5px; height:6px; }
.bar i { display:block; background:#dc8a21; }
article { padding:14px 0; border-bottom:1px solid var(--line); }
article div { display:flex; align-items:center; justify-content:space-between; }
b { color:#ac6300; letter-spacing:2px; }
article p { margin:6px 0 0; white-space:pre-wrap; overflow-wrap:anywhere; }
.record-footer { align-items:center; }
</style>
