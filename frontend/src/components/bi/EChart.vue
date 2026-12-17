<script setup lang="ts">
import { onActivated, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { init, use } from 'echarts/core'
import { BarChart, LineChart, PieChart } from 'echarts/charts'
import {
  DataZoomComponent,
  GridComponent,
  LegendComponent,
  TooltipComponent,
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import type { EChartsOption } from 'echarts'

use([BarChart, LineChart, PieChart, GridComponent, TooltipComponent, LegendComponent, DataZoomComponent, CanvasRenderer])

const props = defineProps<{
  option: EChartsOption
}>()

const emit = defineEmits<{
  'chart-click': [params: unknown]
}>()

const el = ref<HTMLDivElement>()
let chart: ReturnType<typeof init> | null = null
let observer: ResizeObserver | null = null

onMounted(() => {
  if (!el.value) return
  chart = init(el.value)
  chart.setOption(props.option)
  chart.on('click', (params) => emit('chart-click', params))
  observer = new ResizeObserver(() => {
    if (!el.value || el.value.clientWidth <= 0 || el.value.clientHeight <= 0) return
    chart?.resize()
  })
  observer.observe(el.value)
})

onActivated(() => {
  requestAnimationFrame(() => {
    if (el.value && el.value.clientWidth > 0 && el.value.clientHeight > 0) {
      chart?.resize()
    }
  })
})

watch(
  () => props.option,
  (option) => chart?.setOption(option, true),
  { deep: true },
)

onBeforeUnmount(() => {
  observer?.disconnect()
  chart?.dispose()
  chart = null
})
</script>

<template>
  <div ref="el" class="chart" />
</template>

<style scoped>
.chart {
  width: 100%;
  height: 100%;
}
</style>
