<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { Search, MapPin, Clock3, ArrowUpRight, ArrowRight, LayoutGrid, ChevronDown, CalendarDays, Check, SlidersHorizontal } from 'lucide-vue-next'
import { api, useSession, fail, hour, yuan, localTime, type Venue, type Slot } from './api'
defineEmits(['rules'])
const session=useSession(), router=useRouter()
const venues=ref<Venue[]>([]), category=ref('全部'), query=ref(''), fee=ref('全部价格')
const today=ref(''), day=ref(''), duration=ref(60), chosen=ref<Venue>(), selected=ref<Slot>()
const dialog=ref(false), loading=ref(false), failed=ref(false), submitting=ref(false)
const slots=ref<Slot[]>([]), availabilityError=ref(false)
const filtered=computed(()=>venues.value.filter(v=>
  (category.value==='全部'||category.value===v.sport) &&
  (fee.value==='全部价格'||(fee.value==='免费')===(v.price===0)) &&
  (v.name+v.sport+v.location).includes(query.value.trim())))
const days=computed(()=>Array.from({length:8},(_,i)=>{
  const dt=new Date(Date.parse(today.value)+i*86400000)
  return {value:dt.toISOString().slice(0,10),label:i===0?'今天':i===1?'明天':'周'+'日一二三四五六'[dt.getUTCDay()]}
}))
async function load(){
  failed.value=false
  try {
    const data=await api<{items:Venue[];now:string}>('/venues')
    venues.value=data.items
    today.value=data.now.slice(0,10)
    session.offset=localTime(data.now)-Date.now()
  } catch(e){ failed.value=true;fail(e) }
}
onMounted(load)
function choose(v: Venue){
  if(session.staff){ router.push('/admin');return }
  chosen.value=v
  day.value=today.value
  duration.value=60
  dialog.value=true
}
let seq=0
async function refresh(){
  if(!dialog.value || !chosen.value) return
  const ticket=++seq
  selected.value=undefined
  slots.value=[]
  loading.value=true
  availabilityError.value=false
  try {
    const data=await api<{slots:Slot[]}>('/venues/'+chosen.value.id+'/availability?date='+day.value+'&minutes='+duration.value)
    if(ticket===seq) slots.value=data.slots
  } catch(e){ if(ticket===seq){availabilityError.value=true;fail(e)} }
  finally{if(ticket===seq) loading.value=false}
}
watch([dialog,day,duration,()=>session.user],refresh)
async function reserve(){
  if(!session.user){ session.login();return }
  if(!selected.value||!chosen.value) return
  submitting.value=true
  try {
    await api('/reservations',{venueId:chosen.value.id,start:selected.value.start,minutes:duration.value,expectedAmount:selected.value.amount})
    ElMessage.success(selected.value.amount?'时段已保留，请完成模拟支付':'预约成功')
    dialog.value=false
    await router.push('/orders')
  } catch(e) {fail(e);await refresh()} finally{submitting.value=false}
}
</script>
<template>
  <section class="hero">
    <div class="eyebrow"><span></span> CAMPUS SPORTS</div>
    <h1>今天，去哪儿运动？</h1>
    <p>选好场地和时间，轻松开启校园运动生活。</p>
    <button @click="$emit('rules')">查看预约须知 <ArrowRight :size="16"/></button>
  </section>
  <div class="heading">
    <h2>探索场地</h2>
    <div class="filters">
      <label class="search"><Search :size="17"/><input v-model="query" type="search" placeholder="搜索场地或位置" aria-label="搜索场地或位置"></label>
      <label class="select"><SlidersHorizontal :size="16"/><select aria-label="价格" v-model="fee"><option>全部价格</option><option>免费</option><option>收费</option></select><ChevronDown :size="15"/></label>
    </div>
  </div>
  <div class="categories">
    <button v-for="sport in ['全部', ...new Set(venues.map(v=>v.sport))]" :key="sport" :class="{active:category===sport}" @click="category=sport">
      <LayoutGrid v-if="sport==='全部'" :size="17"/>
      <svg v-else viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round">
        <path v-if="sport==='羽毛球'" d="m4 15 5 5m-5-5c-4 4 1 9 5 5l12-8c1-1 0-3-2-3 1-2-1-4-3-3 0-2-3-3-4-2l-8 11zm3 1 8-10m-6 12 10-9"/>
        <g v-else-if="sport==='乒乓球'"><path d="M7 8C11 1 18 2 21 7s-2 11-6 11c-3-1-4-1-6 1l-3 3-4-4 4-4c1-1 0-3 1-6Zm0 1 9 9"/><circle cx="19" cy="21" r="2"/></g>
        <g v-else><circle cx="12" cy="12" r="9.5"/><path v-if="sport==='篮球'" d="M5 5 19 19M19 5 5 19M2.5 11Q11 10 12 2.5M12 21.5Q13 14 21.5 13"/><path v-else d="M3 9Q13 12 15 3M9 21Q12 11 21 15"/></g>
      </svg>
      {{sport==='全部'?'全部场地':sport}}
    </button>
  </div>
  <div class="grid">
    <article v-for="v in filtered" :key="v.id" class="venue">
      <button class="photo" @click="choose(v)" :aria-label="'查看'+v.name"><img :src="'/images/'+v.image+'.webp'" :alt="v.name"><span>{{v.indoor?'室内':'室外'}}</span></button>
      <div class="body">
        <h3>{{v.name}}</h3>
        <p><MapPin :size="15"/>{{v.location}}</p>
        <p><Clock3 :size="15"/>{{v.opens.slice(0,5)}} – {{v.closes.slice(0,5)}}</p>
        <div class="bottom"><b>{{yuan(v.price)}}<small v-if="v.price"> / 小时</small></b>
          <button :disabled="v.status!=='OPEN'" @click="choose(v)">{{v.status!=='OPEN'?'暂停预约':session.staff?'管理场地':'立即预约'}}<ArrowUpRight :size="16"/></button>
        </div>
      </div>
    </article>
  </div>
  <div v-if="!filtered.length" class="empty">{{failed?'场地加载失败':today?'没有符合条件的场地':'加载中…'}}
    <button v-if="failed" @click="load">重试</button>
    <button v-else-if="today" @click="query='';category='全部';fee='全部价格'">清空筛选</button>
  </div>
  <ElDialog v-model="dialog" :title="chosen?.name" width="660px" class="dialog booking" align-center>
    <template v-if="chosen && today">
      <p class="description">{{chosen.location}} · {{chosen.description}}</p>
      <h4><CalendarDays :size="16"/>选择日期</h4>
      <div class="days"><button v-for="d in days" :key="d.value" :class="{picked:day===d.value}" @click="day=d.value">{{d.label}}<b>{{d.value.slice(5).replace('-','/')}}</b></button></div>
      <h4>预约时长</h4>
      <div class="durations"><button v-for="m in [60,90,120]" :key="m" :class="{picked:duration===m}" @click="duration=m">{{m/60}} 小时</button></div>
      <h4>选择开始时间 <small>灰色时段不可选</small></h4>
      <div v-if="loading" class="empty">查询中…</div>
      <button v-else-if="availabilityError" @click="refresh">重新查询</button>
      <div class="slots" v-else>
        <button v-for="s in slots" :key="s.start" :title="s.reason || hour(s.start)+'–'+hour(s.end)" :disabled="!!s.reason" :class="{picked:selected===s}" @click="selected=s">{{hour(s.start)}}<Check v-if="selected===s" :size="13"/></button>
      </div>
      <div class="confirm"><div v-if="selected"><b>{{hour(selected.start)}} – {{hour(selected.end)}}　{{yuan(selected.amount)}}</b>
        <small>{{selected.amount?'提交后需完成模拟支付':'提交后立即生效'}}</small></div><span v-else>请选择可用时段</span>
        <button class="primary" :disabled="submitting || (!!session.user && !selected)" @click="reserve">{{session.user?'提交预约':'登录后预约'}}</button>
      </div>
    </template>
  </ElDialog>
</template>
