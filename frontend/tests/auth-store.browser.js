// 用法：登录后在浏览器控制台执行。预期输出 true / false。
// 需要页面已挂载 Pinia（本应用 main.ts 已挂载）。
const app = document.querySelector('#app').__vue_app__
const pinia = app.config.globalProperties.$pinia
const { useAuthStore } = await import('/src/stores/auth.ts')
const store = useAuthStore(pinia)
await store.loadUser(true)
console.log('has workhours:view =', store.hasPermission('workhours:view'))
console.log('has system:admin =', store.hasPermission('system:admin'))
console.log('permissions =', store.permissions)
