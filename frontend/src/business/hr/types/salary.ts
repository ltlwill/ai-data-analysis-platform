export interface SalaryFilterOptions {
  years: string[]
  months: string[]
  positions: string[]
  locations: string[]
  employmentTypes: string[]
}

export interface SalaryKpiGroup {
  laborCost: number
  perCapitaCost: number
  salaryTotal: number
  perCapitaSalary: number
  headcount: number
}

export interface MetricChange {
  previousValue: number | null
  rate: number | null
}

export interface PeriodComparison {
  previousPeriod: string | null
  laborCost: MetricChange
  perCapitaCost: MetricChange
  salaryTotal: MetricChange
  perCapitaSalary: MetricChange
}

export interface MonthlyComparison {
  mom: PeriodComparison
  yoy: PeriodComparison
}

export interface KpiComparison {
  monthly: MonthlyComparison
  yearly: PeriodComparison
}

export interface CostItem {
  name: string
  value: number
}

export interface DepartmentMetric {
  department: string
  headcount: number
  perCapitaCost: number
  perCapitaSalary: number
  children: DepartmentMetric[]
}

export interface DimensionMetric {
  name: string
  headcount: number
  perCapitaCost: number
  perCapitaSalary: number
}

export interface MultiDimension {
  jobLevel: DimensionMetric[]
  seniority: DimensionMetric[]
  education: DimensionMetric[]
}

export interface SalaryDetailRow {
  empNo: string
  name: string
  positionType: string
  salaryType: string
  seniority: string | null
  jobLevel: string
  tax: number
  socialInsurance: number
  housingFund: number
  other: number
  netSalary: number
}

export interface SalaryOverviewResponse {
  asOfMonth: string | null
  filterOptions: SalaryFilterOptions
  monthly: SalaryKpiGroup
  yearly: SalaryKpiGroup
  comparison: KpiComparison
  costComposition: CostItem[]
  departmentComparison: DepartmentMetric[]
  multiDimension: MultiDimension
  details: SalaryDetailRow[]
}
