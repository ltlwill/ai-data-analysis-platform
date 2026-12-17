import type { SalaryOverviewResponse } from '../types/salary'
import { request } from '../../../api/http'

export interface SalaryOverviewParams {
  year?: string
  month?: string
  positionType?: string
  location?: string
  employmentType?: string
  refresh?: boolean
}

export const salaryApi = {
  overview(params: SalaryOverviewParams = {}) {
    return request<SalaryOverviewResponse>({
      url: '/hr/salary/overview',
      method: 'get',
      params,
      timeout: 60000,
    })
  },
}
