<script setup lang="ts">
import { computed, h, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import {
  NButton,
  NDataTable,
  NEmpty,
  NIcon,
  NInput,
  NRadioButton,
  NRadioGroup,
  NSelect,
  NSpin,
  useMessage,
  type DataTableColumns,
} from 'naive-ui'
import { CashOutline } from '@vicons/ionicons5'
import type { EChartsOption } from 'echarts'
import copy from 'copy-to-clipboard'
import dayjs from 'dayjs'
import * as XLSX from 'xlsx'
import ChartPanel from '../../../components/bi/ChartPanel.vue'
import EChart from '../../../components/bi/EChart.vue'
import KpiCard from '../../../components/bi/KpiCard.vue'
import { useAuthStore } from '../../../stores/auth'
import { useThemeStore } from '../../../stores/theme'
import { createChartPalette } from '../../../theme/chartPalette'
import { salaryApi } from '../api/salary'
import type {
  DepartmentMetric,
  DimensionMetric,
  MetricChange,
  PeriodComparison,
  SalaryDetailRow,
  SalaryKpiGroup,
  SalaryOverviewResponse,
} from '../types/salary'

defineOptions({ name: 'SalaryAnalysisView' })

type Dimension = 'jobLevel' | 'seniority' | 'education'
type Tone = 'default' | 'ok' | 'bad' | 'warn' | 'info' | 'violet' | 'blue'
type SelectValue = string | number | Array<string | number> | null
type KpiMetricKey = 'laborCost' | 'perCapitaCost' | 'salaryTotal' | 'perCapitaSalary'
type TrendDirection = 'up' | 'down' | 'flat'

interface SalaryFilters {
  year: string
  month: string
  positionType: string
  location: string
  employmentType: string
}

interface DetailFilters {
  keyword: string
  positionType: string
  salaryType: string
}

interface KpiTrend {
  label: string
  value: string
  hint: string
  direction: TrendDirection
  tooltip: string
}

interface KpiItem {
  label: string
  value: string
  foot: string
  tone: Tone
  trends: KpiTrend[]
  trendsInline?: boolean
  description: string
}

const METRIC_DESCRIPTIONS: Record<KpiMetricKey, { monthly: string; yearly: string }> = {
  laborCost: {
    monthly:
      '当月人工成本 = 应付工资 + 单位社保 + 单位公积金 + 年终奖 + 离职补贴。环比对比上一自然月，同比对比去年同月；人均指标按各自期间去重人数重新计算。',
    yearly:
      '年度人工成本 = 所选年度内各月人工成本合计（应付工资 + 单位社保 + 单位公积金 + 年终奖 + 离职补贴）。同比对比上一年度同期；人均指标按各自期间去重人数重新计算。',
  },
  perCapitaCost: {
    monthly:
      '当月人均成本 = 当月人工成本 ÷ 当月去重工号人数。环比对比上一自然月，同比对比去年同月；各期间人数按各自期间重新统计。',
    yearly:
      '年度人均成本 = 年度人工成本 ÷ 年度去重工号人数。同比对比上一年度同期；各期间人数按各自期间重新统计。',
  },
  salaryTotal: {
    monthly: '当月薪资总额 = 当月应付工资合计。环比对比上一自然月，同比对比去年同月。',
    yearly: '年度薪资总额 = 所选年度内各月应付工资合计。同比对比上一年度同期。',
  },
  perCapitaSalary: {
    monthly:
      '当月人均薪资 = 当月薪资总额 ÷ 当月去重工号人数。环比对比上一自然月，同比对比去年同月；各期间人数按各自期间重新统计。',
    yearly:
      '年度人均薪资 = 年度薪资总额 ÷ 年度去重工号人数。同比对比上一年度同期；各期间人数按各自期间重新统计。',
  },
}

const ALL = ''
const FALLBACK_POSITIONS = ['IDL', 'DL']
const FALLBACK_SALARY_TYPES = ['时薪', '月薪']
const FALLBACK_LOCATIONS = ['东莞', '深圳']
const FALLBACK_EMPLOYMENTS = ['正式', '派遣']

const message = useMessage()
const authStore = useAuthStore()
const themeStore = useThemeStore()
const chartPalette = computed(() => createChartPalette(themeStore.isDark))
const envLabel = import.meta.env.VITE_ENV_LABEL
const canViewSalaryDetail = computed(() => authStore.hasPermission('hr:salary:detail:view'))

const filters = reactive<SalaryFilters>({
  year: ALL,
  month: ALL,
  positionType: ALL,
  location: ALL,
  employmentType: ALL,
})
const detailFilters = reactive<DetailFilters>({
  keyword: '',
  positionType: ALL,
  salaryType: ALL,
})
const costDimension = ref<Dimension>('jobLevel')
const salaryDimension = ref<Dimension>('jobLevel')
const departmentPath = ref<string[]>([])
const overview = ref<SalaryOverviewResponse | null>(null)
const loading = ref(false)
let requestSeq = 0

const moneyFormatter = new Intl.NumberFormat('zh-CN', {
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
})
const intFormatter = new Intl.NumberFormat('zh-CN')

function formatMoney(value: number | string | null | undefined) {
  const num = Number(value ?? 0)
  return moneyFormatter.format(Number.isFinite(num) ? num : 0)
}

function toWan(value: number | string | null | undefined) {
  const num = Number(value ?? 0)
  return Number.isFinite(num) ? num / 10000 : 0
}

function formatWan(value: number | string | null | undefined) {
  return `${toWan(value).toFixed(2)} 万`
}

function formatWanShort(value: number | string | null | undefined) {
  return `${toWan(value).toFixed(2)}万`
}

function formatKpiMoney(value: number | string | null | undefined) {
  return `¥${toWan(value).toFixed(2)} 万`
}

function formatInt(value: number | null | undefined) {
  return intFormatter.format(value ?? 0)
}

function formatTrend(
  label: string,
  comparison: PeriodComparison | undefined,
  metric: KpiMetricKey,
  showPeriodHint = true,
): KpiTrend {
  const change: MetricChange | undefined = comparison?.[metric]
  const period = comparison?.previousPeriod ?? null
  const hint = showPeriodHint && period ? `较 ${period}` : ''
  const previousText = change?.previousValue != null
    ? `${label} · ${period ? `${period} ` : ''}上期值 ${formatKpiMoney(change.previousValue)}`
    : ''
  if (!change || change.rate == null) {
    const tooltip = !change
      ? `${label}暂无对比数据`
      : change.previousValue != null
        ? `${previousText}，上期基数为 0，无法计算`
        : period
          ? `${label} · ${period} 无对比数据`
          : `${label}暂无对比数据`
    return { label, value: '—', hint, direction: 'flat', tooltip }
  }
  const rate = Number(change.rate)
  const direction: TrendDirection = rate > 0 ? 'up' : rate < 0 ? 'down' : 'flat'
  const value = `${rate > 0 ? '+' : ''}${rate.toFixed(2)}%`
  return { label, value, hint, direction, tooltip: previousText }
}

function formatAxisMoney(value: number) {
  return toWan(value).toFixed(2)
}

function withAll(label: string, values: readonly string[], allLabel = `全部${label}`) {
  return [{ label: allLabel, value: ALL }, ...values.map((value) => ({ label: value, value }))]
}

const yearOptions = computed(() =>
  withAll('年份', overview.value?.filterOptions.years ?? []),
)
const monthOptions = computed(() => {
  const sorted = [...(overview.value?.filterOptions.months ?? [])]
    .filter((month) => /^\d{4}-\d{2}$/.test(month))
    .filter((month) => filters.year === ALL || month.startsWith(`${filters.year}-`))
    .sort((a, b) => b.localeCompare(a))
  return [
    { label: '全部月份', value: ALL },
    ...sorted.map((month) => ({
      label: `${month.slice(0, 4)} 年 ${Number(month.slice(5, 7))} 月`,
      value: month,
    })),
  ]
})
const positionOptions = computed(() =>
  withAll(
    '职位',
    overview.value?.filterOptions.positions?.length
      ? overview.value.filterOptions.positions
      : FALLBACK_POSITIONS,
  ),
)
const locationOptions = computed(() =>
  withAll(
    '地点',
    overview.value?.filterOptions.locations?.length
      ? overview.value.filterOptions.locations
      : FALLBACK_LOCATIONS,
  ),
)
const employmentOptions = computed(() =>
  withAll(
    '用工',
    overview.value?.filterOptions.employmentTypes?.length
      ? overview.value.filterOptions.employmentTypes
      : FALLBACK_EMPLOYMENTS,
  ),
)

function validDepartmentPath(tree: DepartmentMetric[], path: string[]) {
  const valid: string[] = []
  let nodes = tree
  for (const name of path) {
    const node = nodes.find((item) => item.department === name)
    if (!node?.children?.length) break
    valid.push(name)
    nodes = node.children
  }
  return valid
}

async function load(syncLatestPeriod = false, preserveDepartmentPath = false, refresh = false) {
  const seq = ++requestSeq
  loading.value = true
  try {
    const data = await salaryApi.overview({
      year: filters.year || undefined,
      month: filters.month || undefined,
      positionType: filters.positionType || undefined,
      location: filters.location || undefined,
      employmentType: filters.employmentType || undefined,
      refresh: refresh || undefined,
    })
    if (seq !== requestSeq) return
    overview.value = data
    departmentPath.value = preserveDepartmentPath
      ? validDepartmentPath(data.departmentComparison ?? [], departmentPath.value)
      : []
    if (syncLatestPeriod) {
      const latest = data.asOfMonth ?? data.filterOptions.months?.[0] ?? null
      if (latest) {
        filters.year = latest.slice(0, 4)
        filters.month = latest
      }
    }
  } catch (error) {
    if (seq !== requestSeq) return
    message.error(error instanceof Error ? error.message : '薪酬数据加载失败，请稍后重试')
  } finally {
    if (seq === requestSeq) loading.value = false
  }
}

function selectString(value: SelectValue) {
  return typeof value === 'string' ? value : ALL
}

function latestMonthOfYear(year: string) {
  return (overview.value?.filterOptions.months ?? [])
    .filter((month) => month.startsWith(`${year}-`))
    .sort((a, b) => b.localeCompare(a))[0] ?? ALL
}

function onYearChange(value: SelectValue) {
  filters.year = selectString(value)
  if (filters.year) {
    if (filters.month && !filters.month.startsWith(`${filters.year}-`)) {
      filters.month = latestMonthOfYear(filters.year)
    }
  }
  void load()
}

function onMonthChange(value: SelectValue) {
  filters.month = selectString(value)
  void load()
}

function onPositionChange(value: SelectValue) {
  filters.positionType = selectString(value)
  void load()
}

function onLocationChange(value: SelectValue) {
  filters.location = selectString(value)
  void load()
}

function onEmploymentChange(value: SelectValue) {
  filters.employmentType = selectString(value)
  void load()
}

function onReset() {
  const latest = overview.value?.filterOptions.months?.[0] ?? overview.value?.asOfMonth ?? null
  filters.year = latest ? latest.slice(0, 4) : ALL
  filters.month = latest ?? ALL
  filters.positionType = ALL
  filters.location = ALL
  filters.employmentType = ALL
  detailFilters.keyword = ''
  detailFilters.positionType = ALL
  detailFilters.salaryType = ALL
  void load(!latest)
}

function onRefresh() {
  void load(false, true, true)
}

const showBackTop = ref(false)
let scrollTick = 0
let scrollHost: HTMLElement | null = null

function onContentScroll() {
  if (scrollTick) return
  scrollTick = requestAnimationFrame(() => {
    scrollTick = 0
    showBackTop.value = (scrollHost?.scrollTop ?? 0) > 600
  })
}

onMounted(() => {
  scrollHost = document.querySelector<HTMLElement>('.portal-content')
  scrollHost?.addEventListener('scroll', onContentScroll, { passive: true })
  showBackTop.value = (scrollHost?.scrollTop ?? 0) > 600
  void load(true)
})

onBeforeUnmount(() => {
  scrollHost?.removeEventListener('scroll', onContentScroll)
  scrollHost = null
  if (scrollTick) cancelAnimationFrame(scrollTick)
})

function backToTop() {
  if (scrollHost) {
    scrollHost.scrollTo({ top: 0, behavior: 'smooth' })
    return
  }
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

const asOfMonth = computed(() => overview.value?.asOfMonth ?? null)
const allMonthsSelected = computed(() => filters.month === ALL && Boolean(filters.year))

const idleHint = computed(() => (loading.value ? '数据加载中…' : '数据暂不可用'))

function emptyHint(noDataText: string) {
  return overview.value ? noDataText : idleHint.value
}

const kpiItems = computed<KpiItem[]>(() => {
  const data = overview.value
  const pending = loading.value ? '数据加载中…' : '数据暂不可用'
  const monthFoot = data
    ? `${allMonthsSelected.value ? `全部月份 ${filters.year} 年` : `月份 ${data.asOfMonth ?? '-'}`} · 人数 ${formatInt(data.monthly.headcount)} 人`
    : pending
  const yearFoot = data
    ? `年度 ${data.asOfMonth ? data.asOfMonth.slice(0, 4) : '-'} · 年度去重人数 ${formatInt(data.yearly.headcount)} 人`
    : pending
  const monthly: SalaryKpiGroup | null = data?.monthly ?? null
  const yearly: SalaryKpiGroup | null = data?.yearly ?? null
  const monthlyTrends = (metric: KpiMetricKey): KpiTrend[] => [
    formatTrend('环比', data?.comparison?.monthly?.mom, metric, false),
    formatTrend('同比', data?.comparison?.monthly?.yoy, metric, false),
  ]
  const yearlyTrend = (metric: KpiMetricKey): KpiTrend[] => [
    formatTrend('同比', data?.comparison?.yearly, metric),
  ]
  return [
    {
      label: '月度人工成本',
      value: monthly ? formatKpiMoney(monthly.laborCost) : '-',
      foot: monthFoot,
      tone: 'info',
      trends: monthlyTrends('laborCost'),
      trendsInline: true,
      description: METRIC_DESCRIPTIONS.laborCost.monthly,
    },
    {
      label: '月度人均成本',
      value: monthly ? formatKpiMoney(monthly.perCapitaCost) : '-',
      foot: monthFoot,
      tone: 'violet',
      trends: monthlyTrends('perCapitaCost'),
      trendsInline: true,
      description: METRIC_DESCRIPTIONS.perCapitaCost.monthly,
    },
    {
      label: '月度薪资总额',
      value: monthly ? formatKpiMoney(monthly.salaryTotal) : '-',
      foot: monthFoot,
      tone: 'ok',
      trends: monthlyTrends('salaryTotal'),
      trendsInline: true,
      description: METRIC_DESCRIPTIONS.salaryTotal.monthly,
    },
    {
      label: '月度人均薪资',
      value: monthly ? formatKpiMoney(monthly.perCapitaSalary) : '-',
      foot: monthFoot,
      tone: 'blue',
      trends: monthlyTrends('perCapitaSalary'),
      trendsInline: true,
      description: METRIC_DESCRIPTIONS.perCapitaSalary.monthly,
    },
    {
      label: '年度人工成本',
      value: yearly ? formatKpiMoney(yearly.laborCost) : '-',
      foot: yearFoot,
      tone: 'info',
      trends: yearlyTrend('laborCost'),
      description: METRIC_DESCRIPTIONS.laborCost.yearly,
    },
    {
      label: '年度人均成本',
      value: yearly ? formatKpiMoney(yearly.perCapitaCost) : '-',
      foot: yearFoot,
      tone: 'violet',
      trends: yearlyTrend('perCapitaCost'),
      description: METRIC_DESCRIPTIONS.perCapitaCost.yearly,
    },
    {
      label: '年度薪资总额',
      value: yearly ? formatKpiMoney(yearly.salaryTotal) : '-',
      foot: yearFoot,
      tone: 'ok',
      trends: yearlyTrend('salaryTotal'),
      description: METRIC_DESCRIPTIONS.salaryTotal.yearly,
    },
    {
      label: '年度人均薪资',
      value: yearly ? formatKpiMoney(yearly.perCapitaSalary) : '-',
      foot: yearFoot,
      tone: 'blue',
      trends: yearlyTrend('perCapitaSalary'),
      description: METRIC_DESCRIPTIONS.perCapitaSalary.yearly,
    },
  ]
})

const costComposition = computed(() => overview.value?.costComposition ?? [])
const hasCostData = computed(() =>
  costComposition.value.some((item) => Number(item.value) > 0),
)

const DEPARTMENT_LEVEL_LABELS = ['一级部门', '二级部门', '三级部门'] as const

const departmentTree = computed(() => overview.value?.departmentComparison ?? [])
const departmentLevel = computed(() => Math.min(departmentPath.value.length + 1, 3))
const departmentRows = computed(() => {
  let nodes = departmentTree.value
  for (const name of departmentPath.value) {
    const node = nodes.find((item) => item.department === name)
    if (!node?.children?.length) return []
    nodes = node.children
  }
  return nodes
})
const hasDepartmentData = computed(() => departmentRows.value.length > 0)
const canDrillDepartment = computed(() => departmentLevel.value < 3)
const departmentHint = computed(() => {
  const label = DEPARTMENT_LEVEL_LABELS[departmentLevel.value - 1]
  const scope = allMonthsSelected.value ? '所选期间' : '当月'
  const suffix = canDrillDepartment.value ? '，点击柱子可下钻' : '，已是末级部门'
  return `当前为${label}，按${scope}人均口径统计${suffix}`
})

function selectDepartmentDepth(depth: number) {
  departmentPath.value = departmentPath.value.slice(0, depth)
}

function onDepartmentClick(params: unknown) {
  if (!canDrillDepartment.value) return
  const event = params as { componentType?: string; dataIndex?: number }
  if (event.componentType !== 'series' || event.dataIndex == null) return
  const row = departmentRows.value[event.dataIndex]
  if (!row?.children?.length) return
  departmentPath.value = [...departmentPath.value, row.department]
}

const DIMENSION_LABELS: Record<Dimension, string> = {
  jobLevel: '职级',
  seniority: '司龄段',
  education: '学历',
}

function dimensionRows(dimension: Dimension): DimensionMetric[] {
  return overview.value?.multiDimension[dimension] ?? []
}

const costDimensionList = computed(() => dimensionRows(costDimension.value))
const salaryDimensionList = computed(() => dimensionRows(salaryDimension.value))
const costDimensionHint = computed(
  () => `当前按${DIMENSION_LABELS[costDimension.value]}统计${allMonthsSelected.value ? '所选期间' : '当月'}人均成本`,
)
const salaryDimensionHint = computed(
  () => `当前按${DIMENSION_LABELS[salaryDimension.value]}统计${allMonthsSelected.value ? '所选期间' : '当月'}人均薪资`,
)

const costOption = computed<EChartsOption>(() => {
  const palette = chartPalette.value
  const items = costComposition.value
  const colors = [
    palette.salary.payroll,
    palette.salary.social,
    palette.salary.fund,
    palette.salary.severance,
    palette.salary.bonus,
  ]
  return {
    tooltip: {
      trigger: 'item',
      ...palette.tooltip,
      formatter: (params: unknown) => {
        const point = params as { name?: string; value?: number; percent?: number }
        return [
          `<b>${point.name ?? '-'}</b>`,
          `金额 ${formatWan(point.value ?? 0)}`,
          `占比 ${point.percent ?? 0}%`,
        ].join('<br/>')
      },
    },
    legend: {
      bottom: 0,
      left: 'center',
      icon: 'circle',
      itemWidth: 10,
      itemHeight: 10,
      itemGap: 12,
      textStyle: { color: palette.legendText, fontSize: 11 },
    },
    series: [
      {
        name: '人工成本构成',
        type: 'pie',
        radius: ['40%', '64%'],
        center: ['50%', '45%'],
        avoidLabelOverlap: true,
        itemStyle: { borderColor: 'transparent', borderWidth: 2 },
        label: {
          show: true,
          color: palette.label,
          fontSize: 11,
          lineHeight: 15,
          formatter: (params: { name?: string; value?: number; percent?: number }) =>
            `${params.name ?? '-'}\n${formatWanShort(params.value ?? 0)} (${params.percent ?? 0}%)`,
        },
        labelLine: { length: 8, length2: 8, lineStyle: { color: palette.axisLine } },
        data: items.map((item, index) => ({
          name: item.name,
          value: Number(item.value),
          itemStyle: { color: colors[index] ?? palette.salary.payroll },
        })),
      },
    ],
  } as EChartsOption
})

const departmentOption = computed<EChartsOption>(() => {
  const palette = chartPalette.value
  const rows = departmentRows.value
  const rotate = rows.length > 6 ? 30 : 0
  return {
    tooltip: {
      trigger: 'axis',
      ...palette.tooltip,
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as { dataIndex?: number }[]
        const index = list[0]?.dataIndex
        const row = index == null ? undefined : rows[index]
        if (!row) return ''
        const lines = [
          `<b>${row.department}</b>`,
          `人数 ${formatInt(row.headcount)} 人`,
          `人均成本 ${formatWan(row.perCapitaCost)}`,
          `人均薪资 ${formatWan(row.perCapitaSalary)}`,
        ]
        if (canDrillDepartment.value) {
          lines.push(row.children?.length ? '点击柱子下钻下级部门' : '无下级部门')
        }
        return lines.join('<br/>')
      },
    },
    legend: {
      top: 0,
      itemWidth: 12,
      itemHeight: 8,
      textStyle: { fontSize: 11, color: palette.legendText },
    },
    grid: { left: 16, right: 16, top: 44, bottom: rotate ? 54 : 28, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((row) => row.department),
      axisLine: { lineStyle: { color: palette.axisLine } },
      axisTick: { show: false },
      axisLabel: {
        fontSize: 10,
        color: palette.axisText,
        interval: 0,
        rotate,
        width: rotate ? 90 : 70,
        overflow: 'truncate',
      },
    },
    yAxis: {
      type: 'value',
      name: '万元',
      nameTextStyle: { fontSize: 11, color: palette.axisName },
      axisLabel: {
        fontSize: 10,
        color: palette.axisText,
        formatter: (value: number) => formatAxisMoney(value),
      },
      splitLine: { lineStyle: { color: palette.splitLine } },
    },
    series: [
      {
        name: '人均成本',
        type: 'bar',
        data: rows.map((row) => Number(row.perCapitaCost)),
        itemStyle: { color: palette.salary.perCapitaCost, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 28,
        barGap: '20%',
        label: {
          show: true,
          position: 'top',
          fontSize: 9,
          color: palette.label,
          formatter: (params: { value?: number }) => formatWanShort(params.value ?? 0),
        },
      },
      {
        name: '人均薪资',
        type: 'bar',
        data: rows.map((row) => Number(row.perCapitaSalary)),
        itemStyle: { color: palette.salary.perCapitaSalary, borderRadius: [4, 4, 0, 0] },
        barMaxWidth: 28,
        label: {
          show: true,
          position: 'top',
          fontSize: 9,
          color: palette.label,
          formatter: (params: { value?: number }) => formatWanShort(params.value ?? 0),
        },
      },
    ],
  } as EChartsOption
})

function dimensionOption(
  metric: 'perCapitaCost' | 'perCapitaSalary',
  rows: DimensionMetric[],
): EChartsOption {
  const palette = chartPalette.value
  const isCost = metric === 'perCapitaCost'
  const metricName = isCost ? '人均成本' : '人均薪资'
  const rotate = rows.length > 6 ? 30 : 0
  return {
    tooltip: {
      trigger: 'axis',
      ...palette.tooltip,
      axisPointer: { type: 'shadow' },
      formatter: (params: unknown) => {
        const list = (Array.isArray(params) ? params : [params]) as { dataIndex?: number }[]
        const index = list[0]?.dataIndex
        const row = index == null ? undefined : rows[index]
        if (!row) return ''
        return [
          `<b>${row.name}</b>`,
          `人数：${formatInt(row.headcount)} 人`,
          `${metricName}：${formatWan(row[metric])}`,
        ].join('<br/>')
      },
    },
    grid: { left: 16, right: 22, top: 36, bottom: rotate ? 54 : 28, containLabel: true },
    xAxis: {
      type: 'category',
      data: rows.map((row) => row.name),
      axisLine: { lineStyle: { color: palette.axisLine } },
      axisTick: { show: false },
      axisLabel: {
        fontSize: 10,
        color: palette.axisText,
        interval: 0,
        rotate,
        width: rotate ? 90 : 70,
        overflow: 'truncate',
      },
    },
    yAxis: {
      type: 'value',
      name: '万元',
      nameTextStyle: { fontSize: 11, color: palette.axisName },
      axisLabel: {
        fontSize: 10,
        color: palette.axisText,
        formatter: (value: number) => formatAxisMoney(value),
      },
      splitLine: { lineStyle: { color: palette.splitLine } },
    },
    series: [
      {
        name: metricName,
        type: 'bar',
        data: rows.map((row, index) => ({
          value: Number(row[metric]),
          itemStyle: {
            color: palette.categorical[index % palette.categorical.length],
            borderRadius: [4, 4, 0, 0],
          },
        })),
        barMaxWidth: 34,
        label: {
          show: true,
          position: 'top',
          fontSize: 10,
          color: palette.label,
          formatter: (params: { value?: number }) => formatWanShort(params.value ?? 0),
        },
      },
    ],
  } as EChartsOption
}

const dimensionCostOption = computed<EChartsOption>(() =>
  dimensionOption('perCapitaCost', costDimensionList.value),
)
const dimensionSalaryOption = computed<EChartsOption>(() =>
  dimensionOption('perCapitaSalary', salaryDimensionList.value),
)

const detailRows = computed<SalaryDetailRow[]>(() => overview.value?.details ?? [])
const detailPositionOptions = computed(() =>
  withAll(
    '职位类型',
    overview.value?.filterOptions.positions?.length
      ? overview.value.filterOptions.positions
      : FALLBACK_POSITIONS,
    '全部',
  ),
)
const detailSalaryOptions = computed(() => {
  const values = Array.from(
    new Set(detailRows.value.map((row) => row.salaryType).filter(Boolean)),
  )
  return withAll('薪资类型', values.length ? values : FALLBACK_SALARY_TYPES, '全部')
})
const filteredDetailRows = computed<SalaryDetailRow[]>(() => {
  const keyword = detailFilters.keyword.trim().toLowerCase()
  return detailRows.value.filter((row) => {
    if (
      keyword
      && !(row.empNo ?? '').toLowerCase().includes(keyword)
      && !(row.name ?? '').toLowerCase().includes(keyword)
    ) {
      return false
    }
    if (detailFilters.positionType && row.positionType !== detailFilters.positionType) return false
    if (detailFilters.salaryType && row.salaryType !== detailFilters.salaryType) return false
    return true
  })
})
const hasDetailFilters = computed(() =>
  Boolean(
    detailFilters.keyword.trim()
      || detailFilters.positionType
      || detailFilters.salaryType,
  ),
)

function onDetailPositionChange(value: SelectValue) {
  detailFilters.positionType = selectString(value)
}

function onDetailSalaryChange(value: SelectValue) {
  detailFilters.salaryType = selectString(value)
}

function detailConditionText() {
  const parts = [
    `工号/姓名 ${detailFilters.keyword.trim() || '全部'}`,
    `职位类型 ${detailFilters.positionType || '全部'}`,
    `薪资类型 ${detailFilters.salaryType || '全部'}`,
  ]
  return parts.join(' · ')
}

function exportConditionText() {
  const parts = [
    `年份 ${filters.year || '全部'}`,
    `月份 ${filters.month || '全部'}`,
    `职位类型 ${filters.positionType || '全部'}`,
    `办公地点 ${filters.location || '全部'}`,
    `用工类型 ${filters.employmentType || '全部'}`,
    `明细条件 ${detailConditionText()}`,
    `导出时间 ${dayjs().format('YYYY-MM-DD HH:mm')}`,
  ]
  return `查询条件：${parts.join(' · ')}`
}

function exportDetailExcel() {
  const rows = filteredDetailRows.value
  if (!rows.length) return
  const header = [
    '工号', '姓名', '职位类型', '薪资类型', '司龄', '职级',
    '个税(元)', '个人社保(元)', '个人公积金(元)', '其他(元)', '实发工资(元)',
  ]
  const data = rows.map((row) => [
    row.empNo || '',
    row.name || '',
    row.positionType || '',
    row.salaryType || '',
    row.seniority ?? '',
    row.jobLevel || '',
    Number(row.tax),
    Number(row.socialInsurance),
    Number(row.housingFund),
    Number(row.other),
    Number(row.netSalary),
  ])
  const ws = XLSX.utils.aoa_to_sheet([[exportConditionText()], header, ...data])
  const moneyCols = [6, 7, 8, 9, 10]
  for (let r = 2; r < data.length + 2; r++) {
    for (const c of moneyCols) {
      const cell = ws[XLSX.utils.encode_cell({ r, c })]
      if (cell) cell.z = '0.00'
    }
  }
  ws['!cols'] = [12, 12, 10, 10, 10, 10, 12, 12, 12, 12, 14].map((wch) => ({ wch }))
  ws['!merges'] = [{ s: { r: 0, c: 0 }, e: { r: 0, c: header.length - 1 } }]
  const wb = XLSX.utils.book_new()
  XLSX.utils.book_append_sheet(wb, ws, '人员薪资明细')
  const buffer = XLSX.write(wb, { bookType: 'xlsx', type: 'array' }) as ArrayBuffer
  const blob = new Blob([buffer], {
    type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  })
  const link = document.createElement('a')
  link.href = URL.createObjectURL(blob)
  link.download = `人员薪资明细_${dayjs().format('YYYYMMDD_HHmm')}.xlsx`
  link.click()
  URL.revokeObjectURL(link.href)
}

function tagCell(text: string, tone = '') {
  return h('span', { class: ['salary-tag', tone] }, text || '-')
}

async function copyValue(text: string) {
  const ok = await copy(text)
  if (ok) message.success(`已复制：${text}`)
  else message.error('复制失败，请手动选择复制')
}

function copyCell(text: string) {
  if (!text) return '-'
  return h('span', { class: 'salary-copy-cell' }, [
    h('span', text),
    h(
      'button',
      {
        class: 'salary-copy-btn',
        type: 'button',
        title: '复制',
        onClick: (event: MouseEvent) => {
          event.stopPropagation()
          void copyValue(text)
        },
      },
      [
        h(
          'svg',
          {
            viewBox: '0 0 24 24',
            fill: 'none',
            stroke: 'currentColor',
            'stroke-width': 2,
            'stroke-linecap': 'round',
            'stroke-linejoin': 'round',
          },
          [
            h('rect', { x: 9, y: 9, width: 11, height: 11, rx: 2 }),
            h('path', { d: 'M5 15h-1a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1' }),
          ],
        ),
      ],
    ),
  ])
}

function numberCell(value: number | string, strong = false) {
  return h('span', { class: strong ? 'salary-num-strong' : 'salary-num' }, formatMoney(value))
}

const columns: DataTableColumns<SalaryDetailRow> = [
  { title: '工号', key: 'empNo', width: 110, fixed: 'left', render: (row) => copyCell(row.empNo) },
  { title: '姓名', key: 'name', width: 105, render: (row) => copyCell(row.name) },
  {
    title: '职位类型',
    key: 'positionType',
    width: 90,
    render: (row) =>
      tagCell(
        row.positionType,
        row.positionType === 'IDL' ? 'idl' : row.positionType === 'DL' ? 'dl' : '',
      ),
  },
  {
    title: '薪资类型',
    key: 'salaryType',
    width: 90,
    render: (row) =>
      tagCell(
        row.salaryType,
        row.salaryType === '时薪' ? 'hourly' : row.salaryType === '月薪' ? 'monthly' : '',
      ),
  },
  { title: '司龄', key: 'seniority', width: 80, render: (row) => row.seniority || '-' },
  { title: '职级', key: 'jobLevel', width: 80, render: (row) => row.jobLevel || '-' },
  {
    title: '个税(元)',
    key: 'tax',
    width: 115,
    align: 'right',
    sorter: (a, b) => Number(a.tax) - Number(b.tax),
    render: (row) => numberCell(row.tax),
  },
  {
    title: '个人社保(元)',
    key: 'socialInsurance',
    width: 125,
    align: 'right',
    sorter: (a, b) => Number(a.socialInsurance) - Number(b.socialInsurance),
    render: (row) => numberCell(row.socialInsurance),
  },
  {
    title: '个人公积金(元)',
    key: 'housingFund',
    width: 130,
    align: 'right',
    sorter: (a, b) => Number(a.housingFund) - Number(b.housingFund),
    render: (row) => numberCell(row.housingFund),
  },
  {
    title: '其他(元)',
    key: 'other',
    width: 115,
    align: 'right',
    sorter: (a, b) => Number(a.other) - Number(b.other),
    render: (row) => numberCell(row.other),
  },
  {
    title: '实发工资(元)',
    key: 'netSalary',
    width: 135,
    align: 'right',
    sorter: (a, b) => Number(a.netSalary) - Number(b.netSalary),
    render: (row) => numberCell(row.netSalary, true),
  },
]
</script>

<template>
  <div class="page" :class="{ 'is-loading': loading }">
    <div v-if="loading" class="top-progress" role="progressbar" aria-label="数据查询中">
      <span></span>
    </div>
    <header class="top">
      <div class="top-head">
        <div class="title-group">
          <span class="title-badge" aria-hidden="true">
            <n-icon :size="18"><CashOutline /></n-icon>
          </span>
          <h1>人员薪酬分析</h1>
        </div>
      </div>
      <div class="top-body">
        <div class="sub">
          数据截至 {{ asOfMonth || '-' }} · 指标与图表单位：万元 · 明细表单位：元
          <template v-if="envLabel"> · {{ envLabel }}</template>
          <template v-if="loading"> · 数据加载中…</template>
        </div>
      </div>
    </header>

    <section class="filters-card salary-filters" aria-label="薪酬筛选条件">
      <div class="field">
        <label>年份</label>
        <n-select
          :value="filters.year"
          :options="yearOptions"
          style="width: 124px"
          @update:value="onYearChange"
        />
      </div>
      <div class="field">
        <label>月份</label>
        <n-select
          :value="filters.month"
          :options="monthOptions"
          style="width: 146px"
          @update:value="onMonthChange"
        />
      </div>
      <div class="field">
        <label>职位类型</label>
        <n-select
          :value="filters.positionType"
          :options="positionOptions"
          style="width: 112px"
          @update:value="onPositionChange"
        />
      </div>
      <div class="field">
        <label>办公地点</label>
        <n-select
          :value="filters.location"
          :options="locationOptions"
          style="width: 112px"
          @update:value="onLocationChange"
        />
      </div>
      <div class="field">
        <label>用工类型</label>
        <n-select
          :value="filters.employmentType"
          :options="employmentOptions"
          style="width: 112px"
          @update:value="onEmploymentChange"
        />
      </div>
      <n-button secondary :loading="loading" @click="onRefresh">
        <template #icon>
          <n-icon aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M21 12a9 9 0 1 1-2.64-6.36" />
              <polyline points="21 3 21 9 15 9" />
            </svg>
          </n-icon>
        </template>
        刷新
      </n-button>
      <n-button secondary @click="onReset">
        <template #icon>
          <n-icon aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <path d="M3 12a9 9 0 1 0 3-6.7" />
              <polyline points="3 4 3 9 8 9" />
            </svg>
          </n-icon>
        </template>
        重置
      </n-button>
    </section>

    <section class="salary-kpis" aria-label="核心指标">
      <KpiCard
        v-for="item in kpiItems"
        :key="item.label"
        :label="item.label"
        :value="item.value"
        :foot="item.foot"
        :tone="item.tone"
        :trends="item.trends"
        :trends-inline="item.trendsInline ?? false"
        :description="item.description"
      />
    </section>

    <div class="grid-2">
      <ChartPanel
        title="人工成本构成（月）"
        :hint="asOfMonth ? `${allMonthsSelected ? `${filters.year} 年全部月份` : asOfMonth} 人工成本 = 应付工资 + 单位社保 + 单位公积金 + 离职补贴 + 年终奖` : '人工成本构成'"
        :height="300"
      >
        <EChart v-if="hasCostData" :option="costOption" />
        <div v-else class="panel-empty">
          <n-spin v-if="loading" size="small" />
          <span>{{ emptyHint('当前条件下暂无人工成本构成数据') }}</span>
        </div>
      </ChartPanel>
      <ChartPanel
        title="部门人均成本 / 薪资对比"
        :hint="departmentHint"
        :height="300"
      >
        <template #extra>
          <div v-if="overview" class="dept-drill" aria-label="部门下钻层级">
            <button
              type="button"
              class="dept-crumb"
              :class="{ active: departmentPath.length === 0 }"
              title="回到一级部门"
              @click="selectDepartmentDepth(0)"
            >
              一级部门
            </button>
            <template v-for="(name, index) in departmentPath" :key="`${index}-${name}`">
              <span class="dept-sep" aria-hidden="true">/</span>
              <button
                type="button"
                class="dept-crumb"
                :class="{ active: index === departmentPath.length - 1 }"
                :title="name"
                @click="selectDepartmentDepth(index + 1)"
              >
                {{ name }}
              </button>
            </template>
            <n-button
              v-if="departmentPath.length"
              size="tiny"
              secondary
              @click="selectDepartmentDepth(departmentPath.length - 1)"
            >
              返回上级
            </n-button>
          </div>
        </template>
        <EChart
          v-if="hasDepartmentData"
          :option="departmentOption"
          @chart-click="onDepartmentClick"
        />
        <div v-else class="panel-empty">
          <n-spin v-if="loading" size="small" />
          <span>{{ emptyHint('当前条件下暂无部门数据') }}</span>
        </div>
      </ChartPanel>
    </div>

    <div class="grid-2">
      <ChartPanel title="人均成本多维分析" :hint="costDimensionHint" :height="280">
        <template #extra>
          <n-radio-group v-model:value="costDimension" size="small" aria-label="人均成本维度">
            <n-radio-button value="jobLevel">职级</n-radio-button>
            <n-radio-button value="seniority">司龄段</n-radio-button>
            <n-radio-button value="education">学历</n-radio-button>
          </n-radio-group>
        </template>
        <EChart v-if="costDimensionList.length" :option="dimensionCostOption" />
        <div v-else class="panel-empty">
          <n-spin v-if="loading" size="small" />
          <span>{{ emptyHint('当前条件下暂无多维数据') }}</span>
        </div>
      </ChartPanel>
      <ChartPanel title="人均薪资多维分析" :hint="salaryDimensionHint" :height="280">
        <template #extra>
          <n-radio-group v-model:value="salaryDimension" size="small" aria-label="人均薪资维度">
            <n-radio-button value="jobLevel">职级</n-radio-button>
            <n-radio-button value="seniority">司龄段</n-radio-button>
            <n-radio-button value="education">学历</n-radio-button>
          </n-radio-group>
        </template>
        <EChart v-if="salaryDimensionList.length" :option="dimensionSalaryOption" />
        <div v-else class="panel-empty">
          <n-spin v-if="loading" size="small" />
          <span>{{ emptyHint('当前条件下暂无多维数据') }}</span>
        </div>
      </ChartPanel>
    </div>

    <section v-if="canViewSalaryDetail" class="panel table-panel">
      <header class="table-head">
        <div class="table-title">
          <h2>人员薪资明细</h2>
          <p>
            {{ allMonthsSelected ? `${filters.year} 年全部月份` : `统计月份 ${asOfMonth || '-'}` }} · 共 {{ formatInt(filteredDetailRows.length) }} 条记录<template v-if="hasDetailFilters">（全部 {{ formatInt(detailRows.length) }} 条）</template>
          </p>
        </div>
        <div class="detail-toolbar" aria-label="人员薪资明细筛选条件">
          <div class="field">
            <label>工号/姓名</label>
            <n-input
              v-model:value="detailFilters.keyword"
              size="small"
              clearable
              placeholder="输入工号/姓名搜索"
              style="width: 168px"
            />
          </div>
          <div class="field">
            <label>职位类型</label>
            <n-select
              :value="detailFilters.positionType"
              :options="detailPositionOptions"
              size="small"
              style="width: 116px"
              @update:value="onDetailPositionChange"
            />
          </div>
          <div class="field">
            <label>薪资类型</label>
            <n-select
              :value="detailFilters.salaryType"
              :options="detailSalaryOptions"
              size="small"
              style="width: 116px"
              @update:value="onDetailSalaryChange"
            />
          </div>
          <n-button secondary size="small" :disabled="!filteredDetailRows.length" @click="exportDetailExcel">
            <template #icon>
              <n-icon aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                  <polyline points="7 10 12 15 17 10" />
                  <line x1="12" y1="15" x2="12" y2="3" />
                </svg>
              </n-icon>
            </template>
            导出 Excel
          </n-button>
        </div>
      </header>
      <n-data-table
        :columns="columns"
        :data="filteredDetailRows"
        :bordered="false"
        size="small"
        :scroll-x="1180"
        :pagination="{ pageSize: 15 }"
      >
        <template #empty>
          <n-empty :description="overview ? (hasDetailFilters ? '当前明细筛选条件下暂无人员薪资记录' : '当前筛选条件下暂无人员薪资明细') : idleHint" />
        </template>
      </n-data-table>
      <p class="salary-table-note">
        其他 = 夜班补贴 + 加班费 + 奖金（项目奖及其他）+ 有薪假别工资
      </p>
    </section>

    <button v-show="showBackTop" type="button" class="back-top" aria-label="回到顶部" @click="backToTop">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
        <line x1="12" y1="19" x2="12" y2="5" />
        <polyline points="5 12 12 5 19 12" />
      </svg>
    </button>
  </div>
</template>

<style scoped>
.salary-filters {
  justify-content: flex-start;
}

.salary-kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
  margin-bottom: 16px;
}

.salary-kpis > * {
  min-width: 0;
}

.salary-kpis :deep(.kpi-value) {
  font-size: 24px;
  overflow-wrap: anywhere;
}

.salary-kpis :deep(.kpi-help) {
  opacity: 0;
  transition: opacity 0.18s ease, color 0.18s ease, background-color 0.18s ease;
}

.salary-kpis :deep(.kpi-card:hover .kpi-help),
.salary-kpis :deep(.kpi-card:focus-within .kpi-help),
.salary-kpis :deep(.kpi-help:focus-visible) {
  opacity: 1;
}

@media (hover: none) {
  .salary-kpis :deep(.kpi-help) {
    opacity: 1;
  }
}

.panel-empty {
  gap: 8px;
}

.dept-drill {
  display: flex;
  align-items: center;
  gap: 4px;
  max-width: 100%;
  overflow-x: auto;
  white-space: nowrap;
  scrollbar-width: none;
}

.dept-drill::-webkit-scrollbar {
  display: none;
}

.dept-crumb {
  flex: none;
  max-width: 112px;
  border: 0;
  border-radius: 6px;
  background: transparent;
  padding: 2px 6px;
  font-size: 12px;
  line-height: 18px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  cursor: pointer;
  transition: color 0.15s, background 0.15s;
}

.dept-crumb:hover {
  color: var(--accent);
  background: var(--accent-soft-hover);
}

.dept-crumb.active {
  color: var(--accent);
  background: var(--accent-soft-2);
  font-weight: 600;
}

.dept-sep {
  flex: none;
  color: var(--faint);
  font-size: 12px;
}

.table-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}

.table-title {
  min-width: 0;
}

.detail-toolbar {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 8px 10px;
  flex: 1 1 560px;
  min-width: 0;
}

.detail-toolbar .field {
  flex: none;
}

.detail-toolbar .field label {
  white-space: nowrap;
}

.salary-table-note {
  margin: 10px 0 0;
  font-size: 12px;
  color: var(--muted);
}

@media (max-width: 1200px) {
  .salary-kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 680px) {
  .salary-kpis {
    grid-template-columns: 1fr;
  }

  .salary-filters {
    width: 100%;
  }
}
</style>

<style>
.salary-copy-cell {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 100%;
}

.salary-copy-btn {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 18px;
  height: 18px;
  padding: 0;
  border: 0;
  border-radius: 4px;
  background: none;
  color: var(--icon-muted);
  cursor: pointer;
  opacity: 0.45;
  transition: opacity 0.15s, color 0.15s, background-color 0.15s;
}

.salary-copy-btn svg {
  width: 13px;
  height: 13px;
}

.salary-copy-cell:hover .salary-copy-btn {
  opacity: 1;
}

.salary-copy-btn:hover {
  color: var(--accent);
  background: var(--accent-soft);
}

.salary-tag {
  display: inline-block;
  padding: 0 7px;
  border-radius: 999px;
  font-size: 11px;
  line-height: 18px;
  background: var(--tag-neutral-bg);
  color: var(--tag-neutral-text);
  white-space: nowrap;
}

.salary-tag.idl {
  background: var(--blue-soft);
  color: var(--blue);
}

.salary-tag.dl {
  background: var(--ok-soft);
  color: var(--ok-text);
}

.salary-tag.hourly {
  background: var(--warn-soft);
  color: var(--warn-text);
}

.salary-tag.monthly {
  background: var(--indigo-soft);
  color: var(--indigo);
}

.salary-num {
  color: var(--text-2);
  font-variant-numeric: tabular-nums;
}

.salary-num-strong {
  color: var(--text-strong);
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}
</style>
