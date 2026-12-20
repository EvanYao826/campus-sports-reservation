<script setup lang="ts">
import VenueReviews from './VenueReviews.vue'
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElDialog, ElMessage } from 'element-plus'
import { Search, MapPin, Clock3, BookOpen, ChevronRight, LayoutGrid, ChevronDown, CalendarDays, Check, SlidersHorizontal, House, Sun } from 'lucide-vue-next'
import { api, useSession, fail, hour, yuan, localTime, type Venue, type Slot, venueImage } from './api'
import Activities from './Activities.vue'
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
const durations=computed(()=>{
  const v=chosen.value
  return v ? Array.from({length:(v.maxMinutes-v.minMinutes)/30+1},(_,i)=>v.minMinutes+30*i) : []
})
const days=computed(()=>Array.from({length:1+(chosen.value?.advanceDays ?? 0)},(_,i)=>{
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
const pendingVenue=ref<Venue>()
function startBooking(v: Venue){
  if(session.user) return choose(v)
  pendingVenue.value=v
  session.prompt('登录后选择预约时段')
}
watch(()=>session.auth, auth=>{
  if(auth || !pendingVenue.value) return
  if(session.user?.role==='STUDENT') choose(pendingVenue.value)
  pendingVenue.value=undefined
})
function choose(v: Venue){
  chosen.value=v
  day.value=today.value
  duration.value=v.minMinutes
  dialog.value=true
}
let seq=0
async function refresh(restoreStart?:string){
  if(!dialog.value || !chosen.value) return
  const ticket=++seq
  selected.value=undefined
  slots.value=[]
  loading.value=true
  availabilityError.value=false
  try {
    const data=await api<{venue:Omit<Venue,"hours">;slots:Slot[]}>('/venues/'+chosen.value.id+'/availability?date='+day.value+'&minutes='+duration.value)
    if(ticket===seq) {
      chosen.value={...chosen.value,...data.venue}
      slots.value=data.slots
      if(restoreStart) {
        selected.value=data.slots.find(s=>s.start===restoreStart && !s.reason)
        if(!selected.value) ElMessage.warning('原时段已不可用，请重新选择')
      }
    }
  } catch(e){ if(ticket===seq){availabilityError.value=true;fail(e)} }
  finally{if(ticket===seq) loading.value=false}
}
watch([dialog,day,duration],()=>refresh())
watch(()=>session.user?.id,()=>refresh(selected.value?.start))
async function reserve(){
  if(!session.user) return session.prompt('登录后可继续预约，提交前将重新检查时段')
  if(!selected.value||!chosen.value) return
  submitting.value=true
  try {
    await api('/reservations',{venueId:chosen.value.id,start:selected.value.start,minutes:duration.value,expectedAmount:selected.value.amount,
      expectedPaymentMinutes:chosen.value.paymentMinutes,expectedCancelMinutes:chosen.value.cancelMinutes})
    ElMessage.success(selected.value.amount?'时段已保留，请完成模拟支付':'预约成功')
    dialog.value=false
    await router.push('/orders')
  } catch(e) {fail(e);await refresh()} finally{submitting.value=false}
}
const reviews=ref<Venue>()
</script>
<template>
  <section class="hero">
    <h1>校园场地预约</h1>
    <p>选择场地，查看开放时间与预约规则</p>
    <button @click="$emit('rules')"><BookOpen :size="16"/>查看预约须知 <ChevronRight :size="15"/></button>
  </section>
  <span v-if="today" class="sr-only" aria-live="polite">共 {{filtered.length}} 个场地</span>
  <div class="toolbar">
    <div class="categories" role="group" aria-label="运动类型">
      <button v-for="sport in ['全部', ...new Set(venues.map(v=>v.sport))]" :key="sport" :class="{active:category===sport}" :aria-pressed="category===sport" @click="category=sport">
        <LayoutGrid v-if="sport==='全部'" :size="17"/>
        <svg v-else viewBox="0 0 24 24" width="19" height="19" fill="none" stroke="currentColor" stroke-width="1.65" stroke-linecap="round" stroke-linejoin="round">
          <path v-if="sport==='羽毛球'" d="m4 15 5 5m-5-5c-4 4 1 9 5 5l12-8c1-1 0-3-2-3 1-2-1-4-3-3 0-2-3-3-4-2l-8 11zm3 1 8-10m-6 12 10-9"/>
          <g v-else-if="sport==='乒乓球'"><path d="M7 8C11 1 18 2 21 7s-2 11-6 11c-3-1-4-1-6 1l-3 3-4-4 4-4c1-1 0-3 1-6Zm0 1 9 9"/><circle cx="19" cy="21" r="2"/></g>
          <g v-else><circle cx="12" cy="12" r="9.5"/><path v-if="sport==='篮球'" d="M5 5 19 19M19 5 5 19M2.5 11Q11 10 12 2.5M12 21.5Q13 14 21.5 13"/><path v-else d="M3 9Q13 12 15 3M9 21Q12 11 21 15"/></g>
        </svg>
        {{sport==='全部'?'全部场地':sport}}
      </button>
    </div>
    <div class="filters">
      <label class="search"><Search :size="17"/><input v-model="query" type="search" placeholder="搜索场地或位置" aria-label="搜索场地或位置"></label>
      <label class="select"><SlidersHorizontal :size="16"/><select aria-label="价格" v-model="fee"><option>全部价格</option><option>免费</option><option>收费</option></select><ChevronDown :size="15"/></label>
    </div>
  </div>
  <div class="grid venues">
    <article v-for="v in filtered" :key="v.id" class="venue">
      <button class="photo" @click="choose(v)" :aria-label="'查看'+v.name">
        <img :src="venueImage(v.image)" :alt="v.name">
        <span><House v-if="v.indoor" :size="13"/><Sun v-else :size="14"/>{{v.indoor?'室内':'室外'}}</span>
      </button>
      <div class="body">
        <h3>{{v.name}}</h3>
        <button v-if="v.reviews" class="score" @click="reviews=v">★ {{v.reviews.average.toFixed(1)}} · {{v.reviews.total}} 条评价 <ChevronRight :size="13"/></button>
        <small v-else>暂无评价</small>
        <p><MapPin :size="15"/>{{v.location}}</p>
        <p><Clock3 :size="15"/>{{v.hours.join('、') || '今日休息'}}
          <button v-if="!session.user && v.status==='OPEN' && v.checkinRadius" class="browse-slots" @click="choose(v)">查看时段<ChevronRight :size="13"/></button>
        </p>
        <div class="bottom"><b>{{yuan(v.price)}}<small v-if="v.price"> / 小时起</small></b>
          <button class="primary" :disabled="v.status!=='OPEN' || !v.checkinRadius" @click="startBooking(v)">{{v.status!=='OPEN'||!v.checkinRadius?'暂停预约':'立即预约'}}</button>
        </div>
      </div>
    </article>
  </div>
  <div v-if="!filtered.length" class="empty">{{failed?'场地加载失败':today?'没有符合条件的场地':'加载中…'}}
    <button v-if="failed" @click="load">重试</button>
    <button v-else-if="today" @click="query='';category='全部';fee='全部价格'">清空筛选</button>
  </div>
  <VenueReviews v-if="reviews" :venue="reviews" @close="reviews=undefined"/>
  <Activities preview />
  <ElDialog v-model="dialog" :title="chosen?.name" width="660px" class="dialog booking" align-center>
    <template v-if="chosen && today">
      <p class="description">{{chosen.location}} · {{chosen.description}}</p>
      <small>同场连续预约最多 {{chosen.maxMinutes/60}} 小时。{{chosen.price===0?'免费预约。':'须在 '+chosen.paymentMinutes+' 分钟内且开场前支付。'}}{{chosen.cancelMinutes?'确认后须至少提前 '+chosen.cancelMinutes+' 分钟取消。':'可在开场前取消。'}}</small>
      <p class="checkin-rule">开场前后各 15 分钟内，在场地 {{chosen.checkinRadius}} 米范围内定位签到。</p>
      <small v-if="session.demoCheckin && !chosen.checkinRevision">当前为示例坐标，请先在后台「场地管理」校准签到范围。</small>
      <h4><CalendarDays :size="16"/>选择日期</h4>
      <div class="days"><button v-for="d in days" :key="d.value" :class="{picked:day===d.value}" :aria-pressed="day===d.value" @click="day=d.value">{{d.label}}<b>{{d.value.slice(5).replace('-','/')}}</b></button></div>
      <h4>预约时长</h4>
      <div class="durations"><button v-for="m in durations" :key="m" :class="{picked:duration===m}" :aria-pressed="duration===m" @click="duration=m">{{m/60}} 小时</button></div>
      <h4>选择开始时间 <small>灰色时段不可选</small></h4>
      <div v-if="loading" class="empty">查询中…</div>
      <button v-else-if="availabilityError" @click="dialog=false;load()">刷新场地并重新选择</button>
      <p v-else-if="!slots.length">当天无符合时长的开放时段，请更换日期或时长。</p>
      <div class="slots" v-else>
        <button v-for="s in slots" :key="s.start" :title="s.reason || hour(s.start)+'–'+hour(s.end)" :disabled="!!s.reason" :aria-pressed="selected===s" :class="{picked:selected===s}" @click="selected=s">{{hour(s.start)}}<small v-if="s.reason">{{s.reason}}</small><Check v-if="selected===s" :size="13"/></button>
      </div>
      <div class="confirm"><div v-if="selected"><b>{{hour(selected.start)}} – {{hour(selected.end)}}　{{yuan(selected.amount)}}</b>
        <small>{{selected.amount?'提交后需完成模拟支付':'提交后立即生效'}}</small></div><span v-else>请选择可用时段</span>
        <button class="primary" :disabled="submitting || (!!session.user && !selected)" @click="reserve">{{session.user?'提交预约':'登录后预约'}}</button>
      </div>
    </template>
  </ElDialog>
</template>

<style scoped>
.checkin-rule { color:var(--text); font-size:13px; margin-top:6px; }
.venue .score { color:#98580b; display:flex; gap:4px; align-items:center; padding:4px 0; font-size:13px; }
</style>
