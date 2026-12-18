<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use, type ECharts, type EChartsCoreOption } from 'echarts/core'
import { GridComponent, TooltipComponent, VisualMapComponent } from 'echarts/components'
import { HeatmapChart, LineChart, PieChart } from 'echarts/charts'
import { SVGRenderer } from 'echarts/renderers'

use([SVGRenderer, GridComponent, TooltipComponent, VisualMapComponent, LineChart, PieChart, HeatmapChart])
const props = defineProps<{option:EChartsCoreOption; label:string}>()
const root = ref<HTMLElement>()
let chart: ECharts | undefined
const resize = new ResizeObserver(()=>chart?.resize())
function draw() {
  chart?.setOption({
    animation: !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
    animationDuration: 350,
    textStyle: {fontFamily:'inherit',color:'#596775'},
    ...props.option
  }, {notMerge:true})
}
onMounted(()=>{
  chart=init(root.value!,undefined,{renderer:'svg'})
  resize.observe(root.value!)
  draw()
})
watch(()=>props.option,draw)
onBeforeUnmount(()=>{
  resize.disconnect()
  chart?.dispose()
})
</script>

<template>
  <div ref="root" role="img" :aria-label="label"></div>
</template>
