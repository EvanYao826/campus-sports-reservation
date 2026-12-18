import type { DashboardReport } from './admin'

const dayMs=86400000
const hourLabel=(i:number)=>String(i).padStart(2,'0')+':00'
const tooltip={renderMode:'richText',confine:true,backgroundColor:'#192b3d',borderWidth:0,textStyle:{color:'#fff',fontSize:13}}
const axisLabel={color:'#697988',fontSize:11,hideOverlap:true}
const colors=['#e85c2b','#258980','#527ac9','#e5a136','#9873bc','#93a4b4']

export function buildCharts(report:DashboardReport) {
  const start=Date.parse(report.fromDate)
  const days=Math.round((Date.parse(report.toDate)-start)/dayMs)+1
  const length=days===1?24:days
  const labels=Array.from({length},(_,i)=>days===1?hourLabel(i):new Date(start+i*dayMs).toISOString().slice(5,10).replace('-','/'))
  const current=Array<number>(length).fill(0)
  const previous=Array<number>(length).fill(0)
  const heat=Array.from({length:7},()=>Array<number>(24).fill(0))
  for(const bucket of report.bookings) {
    const day=Date.parse(bucket.day)
    const diff=(day-start)/dayMs
    const series=diff<0?previous:current
    series[days===1?bucket.startHour:(diff+days)%days]+=bucket.total
    if(diff>=0) heat[(new Date(day).getUTCDay()+6)%7][bucket.startHour]+=bucket.total
  }
  const total=current.reduce((a,b)=>a+b,0)
  const past=previous.reduce((a,b)=>a+b,0)
  const trend={
    grid:{top:20,bottom:26,left:28,right:24},
    tooltip:{...tooltip,trigger:'axis',axisPointer:{lineStyle:{color:'#a3b0bc',type:'dashed'}}},
    xAxis:{type:'category',data:labels,boundaryGap:false,axisTick:{show:false},axisLine:{show:false},axisLabel},
    yAxis:{type:'value',minInterval:1,splitNumber:4,max:Math.max(...current,...previous)<4?4:undefined,
      splitLine:{lineStyle:{color:'#e8edf1',type:'dashed'}},axisLabel},
    series:[
      {name:'本期',type:'line',smooth:0.25,data:current,symbol:'circle',symbolSize:7,showSymbol:length<=7,
        lineStyle:{width:3},itemStyle:{color:colors[0],borderColor:'#fff',borderWidth:1.5},
        areaStyle:{color:{type:'linear',x:0,y:0,x2:0,y2:1,colorStops:[
          {offset:0,color:'rgba(239,97,43,.36)'},{offset:1,color:'rgba(239,97,43,.015)'}]}}},
      {name:'上期',type:'line',smooth:0.25,data:previous,showSymbol:false,
        lineStyle:{type:'dashed',width:2},itemStyle:{color:'#7191aa'},z:1}
    ]
  }
  const weekdays=['周一','周二','周三','周四','周五','周六','周日']
  const cells=heat.flatMap((row,y)=>row.map((value,x)=>[x,y,value]))
  const peak=Math.max(...cells.map(c=>c[2]))
  const heatmap={
    grid:{left:34,right:6,top:8,bottom:24},
    tooltip:{...tooltip,formatter:({value:[x,y,n]}:{value:number[]})=>weekdays[y]+' '+hourLabel(x)+'  '+n+' 单'},
    xAxis:{type:'category',data:Array.from({length:24},(_,i)=>hourLabel(i)),axisLabel,axisTick:{show:false},axisLine:{show:false}},
    yAxis:{type:'category',data:weekdays,inverse:true,axisLabel:{...axisLabel,interval:0},axisTick:{show:false},axisLine:{show:false}},
    visualMap:{min:0,max:peak||1,show:false,inRange:{color:['#edf1f5','#ffd6ac','#ff955d','#ce4318']}},
    series:[{type:'heatmap',data:cells,itemStyle:{borderWidth:2,borderColor:'#fff',borderRadius:4}}]
  }
  const counts=new Map<string,number>()
  for(const c of report.courts) if(c.total) counts.set(c.sport,(counts.get(c.sport)??0)+c.total)
  const sports=Array.from(counts,([name,value])=>({name,value})).sort((a,b)=>b.value-a.value)
  if(sports.length>6) sports.push({name:'其余项目',value:sports.splice(5).reduce((n,s)=>n+s.value,0)})
  const legend=sports.map((s,i)=>({...s,color:colors[i],share:Math.round(s.value/total*1000)/10}))
  const donut={
    color:colors,tooltip:{...tooltip,formatter:'{b}  {c} 单  {d}%'},
    series:[{type:'pie',radius:['70%','92%'],avoidLabelOverlap:true,
      label:{show:false},labelLine:{show:false},padAngle:sports.length>1?2:0,
      emphasis:{scaleSize:4},emptyCircleStyle:{color:'#edf1f5'},data:sports}]
  }
  return {days,total,past,trend,heatmap,peak,legend,donut,description:labels.map((l,i)=>l+' '+current[i]+'单').join('，')}
}
