<script setup lang="ts">
defineOptions({ name: 'HrAnalysisView' })

import { NCard, NResult, NTag } from 'naive-ui'
import PageHeader from '../../../layouts/PageHeader.vue'
</script>

<template>
  <div class="hr-page">
    <PageHeader title="人事分析" subtitle="组织、编制与人员结构分析" />
    <main class="hr-body">
      <n-result status="info" title="人事看板建设中" description="本页为业务模板占位，指标口径确定后接入具体数据。">
        <template #footer>
          <n-tag type="info">接入方式见 docs/多业务接入指南.md</n-tag>
        </template>
      </n-result>
      <n-card title="待接入指标" class="hr-card">
        <ul class="hr-list">
          <li>在职人数与编制对比</li>
          <li>部门人员结构</li>
          <li>入离职趋势</li>
        </ul>
      </n-card>
    </main>
  </div>
</template>

<style scoped>
.hr-page {
  min-height: calc(100vh - var(--topbar-height));
}

.hr-body {
  padding: 28px;
}

.hr-card {
  max-width: 520px;
  margin: 0 auto;
}

.hr-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 2;
  color: var(--muted);
}
</style>
