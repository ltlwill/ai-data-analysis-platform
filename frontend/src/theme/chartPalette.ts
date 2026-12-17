export interface ChartPalette {
  tooltip: {
    backgroundColor: string
    borderColor: string
    textStyle: { color: string; fontSize: number }
    axisPointer: { lineStyle: { color: string } }
  }
  axisText: string
  axisName: string
  axisLine: string
  splitLine: string
  legendText: string
  label: string
  series: {
    missing: string
    anomaly: string
    rate: string
    average: string
    normal: string
  }
  salary: {
    payroll: string
    social: string
    fund: string
    severance: string
    bonus: string
    perCapitaCost: string
    perCapitaSalary: string
  }
  categorical: string[]
  dataZoom: {
    backgroundColor: string
    borderColor: string
    fillerColor: string
    handleColor: string
    textStyle: { color: string }
    dataBackground: { lineStyle: { color: string }; areaStyle: { color: string } }
  }
}

const LIGHT_PALETTE: ChartPalette = {
  tooltip: {
    backgroundColor: 'rgba(255,255,255,0.96)',
    borderColor: '#e3e9e8',
    textStyle: { color: '#202a32', fontSize: 12 },
    axisPointer: { lineStyle: { color: '#cfd9d7' } },
  },
  axisText: '#7c8798',
  axisName: '#7c8798',
  axisLine: '#dfe6e5',
  splitLine: '#eef1f6',
  legendText: '#5b6678',
  label: '#7c8798',
  series: {
    missing: '#f0a6a9',
    anomaly: '#e08a00',
    rate: '#e5484d',
    average: '#11685f',
    normal: '#0f9d76',
  },
  salary: {
    payroll: '#11685f',
    social: '#3f78c9',
    fund: '#7c5cd6',
    severance: '#e08a00',
    bonus: '#d9534f',
    perCapitaCost: '#11685f',
    perCapitaSalary: '#3f78c9',
  },
  categorical: [
    '#11685f',
    '#3f78c9',
    '#7c5cd6',
    '#e08a00',
    '#d9534f',
    '#0f9d76',
    '#2b8fa3',
    '#b86b2b',
    '#8e5bb5',
    '#4f8a5b',
  ],
  dataZoom: {
    backgroundColor: '#f7f9f9',
    borderColor: '#e3e9e8',
    fillerColor: 'rgba(17,104,95,0.12)',
    handleColor: '#11685f',
    textStyle: { color: '#7c8798' },
    dataBackground: { lineStyle: { color: '#d7e1df' }, areaStyle: { color: '#edf3f2' } },
  },
}

const DARK_PALETTE: ChartPalette = {
  tooltip: {
    backgroundColor: 'rgba(27,42,47,0.96)',
    borderColor: '#2c444a',
    textStyle: { color: '#e7efee', fontSize: 12 },
    axisPointer: { lineStyle: { color: '#3a555c' } },
  },
  axisText: '#95acab',
  axisName: '#95acab',
  axisLine: '#2c444a',
  splitLine: '#22343a',
  legendText: '#b3c5c3',
  label: '#95acab',
  series: {
    missing: '#ff8a8e',
    anomaly: '#f0a93b',
    rate: '#ff7378',
    average: '#3cc4b2',
    normal: '#39c9a0',
  },
  salary: {
    payroll: '#3cc4b2',
    social: '#6ba6ff',
    fund: '#a78bfa',
    severance: '#f0a93b',
    bonus: '#ff7378',
    perCapitaCost: '#3cc4b2',
    perCapitaSalary: '#6ba6ff',
  },
  categorical: [
    '#3cc4b2',
    '#6ba6ff',
    '#a78bfa',
    '#f0a93b',
    '#ff7378',
    '#39c9a0',
    '#56b7cc',
    '#e0995c',
    '#c4a3ff',
    '#7fcf8f',
  ],
  dataZoom: {
    backgroundColor: '#132023',
    borderColor: '#24383d',
    fillerColor: 'rgba(60,196,178,0.16)',
    handleColor: '#3cc4b2',
    textStyle: { color: '#95acab' },
    dataBackground: { lineStyle: { color: '#2c444a' }, areaStyle: { color: '#1b2c30' } },
  },
}

export function createChartPalette(isDark: boolean): ChartPalette {
  return isDark ? DARK_PALETTE : LIGHT_PALETTE
}
