<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ArrowUpRight, Building2, CalendarCheck2, CalendarDays, ChevronRight, ClipboardCheck,
  Clock3, Contact, FileText, GraduationCap, RefreshCw, Wallet } from 'lucide-vue-next'
import { ElMessage } from 'element-plus'
import type { Overview, ReportFilter } from './admin'
import { orderLabels } from './orderAdmin'
import { api, fail, hour, yuan, venueImage } from './api'
import { buildCharts } from './dashboard'
import DashboardChart from './DashboardChart.vue'

const props=defineProps<{overview:Overview; days?:number; busy:boolean}>()
const emit=defineEmits<{refresh:[]; period:[filter:ReportFilter]}>()
const heat=ref(false)
const report=computed(()=>props.overview.report)
const venues=ref<{id:number;name:string}[]>([])
const from=ref(''), to=ref(''), venueId=ref('')
const canSelect=computed(()=>props.overview.permissions.includes('VENUE_VIEW'))
watch(report,r=>{
  from.value=r?.fromDate || ''
  to.value=r?.toDate || ''
  venueId.value=r?.venueId?String(r.venueId):''
},{immediate:true})
watch(()=>props.overview,async()=>{
  if(report.value && canSelect.value) {
    try { venues.value=await api('/admin/orders/venues') }
    catch(e){venues.value=[];fail(e)}
  } else venues.value=[]
},{immediate:true})
function apply(){
  const span=(Date.parse(to.value)-Date.parse(from.value))/86400000
  if(!Number.isFinite(span) || span<0 || span>=366) return ElMessage.warning('请核对起止日期，最多统计 366 天')
  emit('period',{from:from.value,to:to.value,venueId:venueId.value})
}
const period=computed(()=>{
  const r=report.value
  return '?scope=report&from='+r?.fromDate+'&to='+r?.toDate+(r?.venueId?'&venueId='+r.venueId:'')
})
const states=computed(()=>{
  const counts=new Map(report.value?.states.map(s=>[s.status,s.total]))
  return Object.keys(orderLabels).filter(k=>k!=='IN_USE' && (counts.has(k)||k==='COMPLETED'||k==='NO_SHOW'))
    .map(status=>({status,total:counts.get(status)||0}))
})
const charts=computed(()=>report.value && buildCharts(report.value))
const periods=[{days:1,name:'今日'},{days:7,name:'近7天'},{days:30,name:'近30天'}]
const money=(n:number)=>n.toLocaleString('zh-CN',{minimumFractionDigits:2,maximumFractionDigits:2})
const cards=computed(()=>{
  const d=props.overview, r=report.value, stats=charts.value
  const items=[]
  if(stats) {
    const diff=stats.total-stats.past
    const comparison=stats.days===1?'较前一日':'较前 '+stats.days+' 天'
    items.push({name:'有效预约',value:stats.total,unit:'单',icon:CalendarCheck2,color:'orange',path:'/admin/orders'+period.value,
      hint:comparison+(diff===0?' 持平':(diff>0?' 增加 ':' 减少 ')+Math.abs(diff)+' 单')})
  }
  if(d.venueCount!==null) items.push({name:'开放场地',value:d.openVenues,unit:'块',icon:Building2,color:'teal',path:'/admin/venues',
    hint:'共 '+d.venueCount+' 块 · 暂停 '+(d.venueCount-d.openVenues!)+' 块'})
  if(r?.finance) items.push({name:'净收款',value:'¥'+money(r.finance.net),unit:'',icon:Wallet,color:'blue',path:'/admin/payments'+period.value,
    hint:'收款 ¥'+money(r.finance.receipts)+' · 退款 ¥'+money(r.finance.refunds)})
  if(d.students!==null) items.push({name:'已启用学生',value:d.students,unit:'人',icon:GraduationCap,color:'purple',path:'/admin/students',
    hint:r?.newStudents==null?'全校学生':'本期新增 '+r.newStudents+' 人'})
  else if(r) items.push({name:'累计订单',value:d.orderCount,unit:'单',icon:ClipboardCheck,color:'purple',path:'/admin/orders',
    hint:'全部状态 · 仅负责场地'})
  return items
})
const reminders=computed(()=>{
  const d=props.overview
  return [
    {name:'待审核活动',value:d.pendingActivities,path:'/admin/activities',icon:ClipboardCheck,color:'orange'},
    {name:'漏签待核实',value:d.pendingVerification,path:'/admin/orders?scope=verify',icon:CalendarCheck2,color:'orange'},
    {name:'退款待处理 ≥ 15 分钟',value:d.overdueRefunds,path:'/admin/refunds?scope=overdue',icon:Clock3,color:'amber'},
    {name:'退款失败',value:d.failedRefunds,path:'/admin/refunds?scope=failed',icon:Wallet,color:'amber'},
    {name:'待支付订单',value:d.pendingPayments,path:'/admin/orders?scope=pending',icon:Clock3,color:'amber'},
    {name:'今日预约总量',value:d.todayTotal,path:'/admin/orders?scope=today',icon:CalendarDays,color:'teal'},
    {name:'当前待签到',value:d.checkinDue,path:'/admin/orders?scope=due',icon:Clock3,color:'amber'},
    {name:'正在使用',value:d.inUse,path:'/admin/orders?scope=using',icon:CalendarCheck2,color:'teal'},
    {name:'已启用管理人员',value:d.staff,path:'/admin/staff',icon:Contact,color:'blue'}
  ].filter(r=>r.value!==null)
})
</script>

<template>
  <section class="admin-content dashboard" :aria-busy="busy">
    <div class="heading">
      <div class="title">
        <h1>工作台</h1>
        <small v-if="report"><CalendarDays :size="14"/>{{report.fromDate===report.toDate?'':report.fromDate+' 至 '}}{{report.toDate}}</small>
      </div>
      <div class="tools">
        <div v-if="report" class="segments" role="group" aria-label="统计范围">
          <button v-for="p in periods" :key="p.days" :aria-pressed="days===p.days" :disabled="busy"
            @click="emit('period',{days:p.days,venueId})">{{p.name}}</button>
        </div>
        <button class="outline" :disabled="busy" @click="$emit('refresh')" aria-label="刷新"><RefreshCw :size="16"/>刷新</button>
      </div>
    </div>
    <form v-if="report" class="report-form" @submit.prevent="apply">
      <label v-if="canSelect">统计场地
        <select v-model="venueId" :disabled="busy">
          <option value="">全部授权场地</option>
          <option v-for="v in venues" :key="v.id" :value="String(v.id)">{{v.name}}</option>
        </select>
      </label>
      <label>开始日期<input type="date" v-model="from" required min="1001-01-01" max="9998-12-31" :disabled="busy"></label>
      <label>结束日期<input type="date" v-model="to" required :min="from" max="9998-12-31" :disabled="busy"></label>
      <button class="primary" :disabled="busy">查询统计</button>
      <button type="button" class="outline" :disabled="busy" @click="emit('period',{days:7})">重置</button>
    </form>
    <div v-if="!cards.length" class="empty">暂无可用功能，请联系系统管理员授权。</div>
    <p v-else-if="overview.staff==null && overview.venueCount===0" class="notice">尚未分配负责场地，请联系系统管理员。</p>
    <div class="metrics">
      <RouterLink v-for="card in cards" :key="card.name" :to="card.path" class="panel" :class="card.color">
        <div class="metric-name"><i><component :is="card.icon" :size="18"/></i>{{card.name}}<ArrowUpRight :size="16"/></div>
        <strong>{{card.value}}<span>{{card.unit}}</span></strong>
        <small>{{card.hint}}</small>
      </RouterLink>
    </div>
    <template v-if="charts && report">
      <div class="panel breakdown">
        <strong>{{report.venueId?report.courts[0]?.name:'全部授权场地'}} · 履约与对账</strong>
        <RouterLink v-for="s in states" :key="s.status" :to="'/admin/orders'+period+'&status='+s.status">
          {{orderLabels[s.status]}} <b>{{s.total}}</b>
        </RouterLink>
        <template v-if="report.finance">
          <RouterLink :to="'/admin/payments'+period">收款 ¥{{money(report.finance.receipts)}}</RouterLink>
          <RouterLink :to="'/admin/refunds'+period">退款 ¥{{money(report.finance.refunds)}}</RouterLink>
        </template>
      </div>
      <div class="panels">
        <article class="panel">
          <div class="bar">
            <h2>预约分析</h2>
            <div class="segments" role="group" aria-label="图表类型">
              <button :aria-pressed="!heat" @click="heat=false">预约趋势</button>
              <button :aria-pressed="heat" @click="heat=true">时段热力图</button>
            </div>
          </div>
          <div class="key" v-if="!heat">
            <span>按开场时间 · 单</span>
            <span class="line">本期</span><span class="line dashed">上期</span>
          </div>
          <div v-else class="key"><span>按星期和开场小时汇总</span>0 <span class="scale"></span> {{charts.peak}} 单</div>
          <DashboardChart class="trend" :option="heat?charts.heatmap:charts.trend"
            :label="heat?'时段热力图，最高 '+charts.peak+' 单':'本期预约趋势，'+charts.description"/>
        </article>
        <article class="panel distribution">
          <div class="bar"><h2>运动类型分布</h2><small>按有效预约</small></div>
          <div class="pie-area">
            <div class="ring">
              <DashboardChart class="donut" :option="charts.donut" label="各运动类型预约占比"/>
              <div><strong>{{charts.total}}</strong><small>预约单量</small></div>
            </div>
            <div v-if="charts.legend.length" class="legend">
              <div v-for="(s,i) in charts.legend" :key="i">
                <span :style="{background:s.color}"></span><span :title="s.name">{{s.name}}</span>
                <b>{{s.value}} 单</b><small>{{s.share}}%</small>
              </div>
            </div>
            <p v-else>本期暂无有效预约</p>
          </div>
        </article>
        <article class="panel">
          <div class="bar"><h2>场地预约排行</h2><small>按本期有效预约排序</small></div>
          <div class="ranking">
            <div v-for="(court,index) in report.courts.slice(0,5)" :key="court.id" class="rank">
              <b>{{court.total?index+1:'–'}}</b><img :src="venueImage(court.image)" alt="">
              <span :title="court.name">{{court.name}}</span>
              <div><div :style="{width:(court.total/(report.courts[0].total||1))*100+'%'}"></div></div>
              <strong>{{court.total}} 单</strong>
            </div>
            <p v-if="!report.courts.length">本期暂无场地预约记录</p>
          </div>
        </article>
        <article class="panel">
          <div class="bar"><h2>待办与速览</h2><small>{{hour(overview.updatedAt)}} 更新</small></div>
          <RouterLink class="task" v-for="r in reminders" :key="r.name" :to="r.path" :class="r.color">
            <i><component :is="r.icon" :size="16"/></i>{{r.name}}<b>{{r.value}}</b><ChevronRight :size="15"/>
          </RouterLink>
        </article>
      </div>
      <article class="panel recent">
        <div class="bar"><h2>最新预约</h2><RouterLink :to="report.venueId?'/admin/orders?venueId='+report.venueId:'/admin/orders'">{{report.venueId?'该场地订单':'全部订单'}} <ChevronRight :size="15"/></RouterLink></div>
        <div v-if="report.latest.length" class="table">
          <table>
            <thead><tr><th>场地</th><th>预约人</th><th>使用时段</th><th v-if="report.finance">订单金额</th><th>状态</th><th class="order-action">操作</th></tr></thead>
            <tbody><tr v-for="o in report.latest" :key="o.reservationNo">
              <td><RouterLink :to="{path:'/admin/orders',query:{no:o.reservationNo}}"><div><img :src="venueImage(o.image)" alt="">{{o.name}}</div></RouterLink></td><td class="student">{{o.username}}</td>
              <td class="when">{{o.startTime.slice(0,10)}}　{{hour(o.startTime)}}–{{hour(o.endTime)}}</td>
              <td class="amount" v-if="report.finance">{{yuan(o.amount!)}}</td>
              <td class="state"><span class="tag" :class="o.attendance || o.status">{{orderLabels[o.attendance || o.status]}}</span></td>
              <td class="order-action">
                <RouterLink class="order-detail-link" :to="{path:'/admin/orders',query:{no:o.reservationNo}}">
                  <FileText :size="15" aria-hidden="true"/>订单详情
                </RouterLink>
              </td>
            </tr></tbody>
          </table>
        </div>
        <p v-else>暂无预约订单</p>
      </article>
      <p class="footnote">有效预约按开场时间统计，含已确认、已完成和爽约订单。{{report.finance?'模拟收退款按发生时间统计。':''}}最新预约按所选场地展示，不限日期。场地与人员总数、待办与速览显示全部授权范围。</p>
    </template>
  </section>
</template>

<style scoped src="./styles/dashboard.css"></style>
