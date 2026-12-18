<script setup lang="ts">
import { times, type Schedule } from './venueSettings'
const { schedule } = defineProps<{schedule:Schedule}>()
const weekdays=['周一','周二','周三','周四','周五','周六','周日']
function add(day:number) {
  schedule.weekly.push({weekDay:day,startTime:'08:00',endTime:'22:00'})
}
function copyMonday() {
  const monday=schedule.weekly.filter(w=>w.weekDay===1)
  if(!confirm('用周一的开放时段替换周二至周日？特殊日期将保留。')) return
  schedule.weekly=weekdays.flatMap((_,i)=>monday.map(w=>({...w,weekDay:i+1})))
}
</script>

<template>
  <div class="calendar">
    <div class="bar"><b>每周开放时间</b><button type="button" @click="copyMonday">将周一应用到全周</button></div>
    <small>相接的时段会合并，移除当天全部时段表示休息。</small>
    <div class="weekday" v-for="(label,i) in weekdays" :key="label">
      <b>{{label}}</b>
      <div>
        <small v-if="!schedule.weekly.some(w=>w.weekDay===i+1)">休息</small>
        <div class="range" v-for="w in schedule.weekly.filter(w=>w.weekDay===i+1)" :key="schedule.weekly.indexOf(w)">
          <select :aria-label="label+'开始'" :value="w.startTime.slice(0,5)" @change="w.startTime=($event.target as HTMLSelectElement).value">
            <option v-for="t in times" :key="t">{{t}}</option>
          </select>至
          <select :aria-label="label+'结束'" :value="w.endTime.slice(0,5)" @change="w.endTime=($event.target as HTMLSelectElement).value">
            <option v-for="t in times" :key="t">{{t}}</option>
          </select>
          <button type="button" @click="schedule.weekly.splice(schedule.weekly.indexOf(w),1)">移除</button>
        </div>
      </div>
      <button type="button" @click="add(i+1)">添加</button>
    </div>
    <div class="bar"><b>特殊日期</b>
      <button type="button" @click="schedule.special.push({specialDate:'',startTime:null,endTime:null})">添加日期</button>
    </div>
    <small>指定日期优先于周历，可全天休息或单独开放一个时段。</small>
    <div v-for="(s,i) in schedule.special" :key="i" class="rule-box">
      <div class="bar">
        <input type="date" required aria-label="特殊日期" v-model="s.specialDate">
        <label class="check"><input type="checkbox" :checked="!s.startTime"
          @change="s.endTime=s.startTime?null:'22:00';s.startTime=s.startTime?null:'08:00'">全天休息</label>
        <button type="button" @click="schedule.special.splice(i,1)">移除</button>
      </div>
      <div v-if="s.startTime && s.endTime" class="range">
        <select aria-label="特殊日期开始" :value="s.startTime.slice(0,5)" @change="s.startTime=($event.target as HTMLSelectElement).value"><option v-for="t in times" :key="t">{{t}}</option></select>至
        <select aria-label="特殊日期结束" :value="s.endTime.slice(0,5)" @change="s.endTime=($event.target as HTMLSelectElement).value"><option v-for="t in times" :key="t">{{t}}</option></select>
      </div>
    </div>
  </div>
</template>

<style scoped>
.weekday { display:grid; grid-template-columns:auto 1fr auto; gap:12px; align-items:center; padding:8px 0; border-bottom:1px solid var(--line); }
.range { display:flex; gap:8px; align-items:center; margin:4px 0; }
.range select { width:min(29%,120px); }
button { color:var(--accent); }
.calendar .bar input { width:auto; }
.calendar .bar .check { display:flex; align-items:center; }
@media(max-width:480px) {
  .weekday, .range { gap:4px; font-size:13px; }
  .range select { padding-inline:1px; width:32%; }
}
</style>
