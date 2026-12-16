import type { OverviewResponse } from '../types/analysis'
import { request } from '../../../api/http'

export const analysisApi = {
  overview(params: { start?: string; end?: string; refresh?: boolean } = {}) {
    return request<OverviewResponse>({
      url: '/analysis/overview',
      method: 'get',
      params,
      timeout: 60000,
    })
  },
}
