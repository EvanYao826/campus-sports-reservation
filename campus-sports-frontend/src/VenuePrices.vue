<script setup lang="ts">
import { computed, ref } from 'vue'
import { campusDate, times, type Prices } from './venueSettings'
import { yuan } from './api'
const { prices } = defineProps<{prices:Prices}>()
const date = ref(campusDate()), start = ref('09:00'), minutes = ref(60)
function add() {
  prices.rates.push({dayType:'ALL',effectiveDate:campusDate(),endDate:null,startTime:'08:00',endTime:'22:00',unitPrice:15})
}
const preview = computed(()=>{
  if (!date.value) return '请选择试算日期'
  const weekday = new Date(date.value).getUTCDay()
  const dayType = weekday===0 || weekday===6 ? 'WEEKEND' : 'WEEKDAY'
  const offset = times.indexOf(start.value)
  let cents = 0
  for(let i=0;i<minutes.value/30;i++) {
    const t = times[offset+i]
    if (!t) return '超出当天范围'
    const matches = prices.rates.filter(r=>(r.dayType==='ALL'||r.dayType===dayType)
      && r.effectiveDate && r.effectiveDate<=date.value && (!r.endDate || r.endDate>=date.value)
      && r.startTime.slice(0,5)<=t && r.endTime.slice(0,5)>t)
    if(matches.length>1) return '规则重叠'
    if(!matches.length) return '未定价，不可预约'
    if(!(matches[0].unitPrice>0)) return '请输入有效单价'
    cents+=Math.round(matches[0].unitPrice*100)
  }
  return yuan(Math.round(cents/2)/100)
})
</script>

<template>
  <label>收费方式<select v-model="prices.pricingType"><option value="FREE">免费</option><option value="PAID">按时收费</option></select></label>
  <p v-if="prices.pricingType==='FREE'">免费场地每次预约为 0 元，原有价格规则保留但不参与计费。</p>
  <template v-else>
    <div class="bar"><b>分时计价</b><button type="button" @click="add">添加价格</button></div>
    <small>按半小时分段，合计后四舍五入到分。缺价时段不可预约。结束日期包含当天，留空表示长期有效。</small>
    <section v-for="(r,i) in prices.rates" :key="i" class="rule-box">
      <div class="bar"><b>规则 {{i+1}}</b><button type="button" @click="prices.rates.splice(i,1)">移除</button></div>
      <div class="pair">
        <label>适用日期<select v-model="r.dayType"><option value="ALL">每天</option><option value="WEEKDAY">周一至周五</option><option value="WEEKEND">周六、周日</option></select></label>
        <label>每小时单价（元）<input v-model.number="r.unitPrice" type="number" required min="0.01" max="999999.99" step="0.01"></label>
        <label>生效日期<input v-model="r.effectiveDate" type="date" required></label>
        <label>结束日期<input :value="r.endDate || ''" @input="r.endDate=($event.target as HTMLInputElement).value || null" type="date" :min="r.effectiveDate"></label>
        <label>开始时间<select :value="r.startTime.slice(0,5)" @change="r.startTime=($event.target as HTMLSelectElement).value"><option v-for="t in times" :key="t">{{t}}</option></select></label>
        <label>结束时间<select :value="r.endTime.slice(0,5)" @change="r.endTime=($event.target as HTMLSelectElement).value"><option v-for="t in times" :key="t">{{t}}</option></select></label>
      </div>
    </section>
    <div class="bar"><b>价格试算</b><strong>{{preview}}</strong></div>
    <small>预览当前填写的价格，不检查开放日历、限时和占用。</small>
    <div class="pair">
      <label>试算日期<input type="date" v-model="date"></label>
      <label>开始时刻<select v-model="start"><option v-for="t in times" :key="t">{{t}}</option></select></label>
      <label>试算时长<select v-model="minutes"><option v-for="i in 24" :key="i" :value="i*30">{{i*30}} 分钟</option></select></label>
    </div>
  </template>
</template>
<style scoped>
button, strong { color:var(--accent); }
</style>
