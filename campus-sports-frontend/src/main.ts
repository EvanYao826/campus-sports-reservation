import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { createRouter, createWebHashHistory } from 'vue-router'
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/dialog/style/css'
import 'element-plus/es/components/overlay/style/css'
import 'element-plus/es/components/base/style/css'
import './style.css'
import App from './App.vue'
import Venues from './Venues.vue'
import Orders from './Orders.vue'
import Admin from './Admin.vue'
import Activities from './Activities.vue'
import { useSession } from './api'

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', component: Venues },
    { path: '/login', component: Venues, meta: {guest: true} },
    { path: '/register', component: Venues, meta: {guest: true} },
    { path: '/notices', component: () => import('./Notices.vue'), meta: {student: true} },
    { path: '/orders', component: Orders, meta: {student: true} },
    { path: '/activities', component: Activities },
    { path: '/activities/new', component: () => import('./ActivityForm.vue'), meta: {student: true} },
    { path: '/admin', redirect: '/admin/dashboard' },
    { path: '/admin/login', component: () => import('./AdminLogin.vue'), meta: {staff: true, guest: true} },
    { path: '/admin/venues', component: Admin, meta: {staff: true} },
    { path: '/admin/dashboard', component: Admin, meta: {staff: true} },
    { path: '/admin/maintenance', component: Admin, meta: {staff: true} },
    { path: '/admin/orders', component: Admin, meta: {staff: true} },
    { path: '/admin/payments', component: Admin, meta: {staff: true} },
    { path: '/admin/refunds', component: Admin, meta: {staff: true} },
    { path: '/admin/students', component: Admin, meta: {staff: true, admin: true} },
    { path: '/admin/staff', component: Admin, meta: {staff: true, admin: true} },
    { path: '/admin/roles', component: Admin, meta: {staff: true, admin: true} },
    { path: '/admin/announcements', component: Admin, meta: {staff: true, admin: true} },
    { path: '/admin/activities', component: Admin, meta: {staff: true, admin: true} },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ],
  scrollBehavior: () => ({ top: 0 })
})
router.beforeEach(async (to, from) => {
  if (to.path === '/admin/activities' && to.query.tab === 'announcements') return '/admin/announcements'
  const session = useSession()
  const adminPortal = !!to.meta.staff
  if (adminPortal !== session.adminPortal) {
    session.$reset()
    session.adminPortal = adminPortal
  }
  if (!session.ready) {
    try { await session.refresh() }
    catch {
      if (adminPortal === session.adminPortal) session.offline = true
      return
    }
    session.offline = false
  }
  if (adminPortal) {
    if (to.meta.guest) return session.staff ? '/admin/dashboard' : true
    if (!session.staff) return { path:'/admin/login', query:{next:to.fullPath} }
    if (to.meta.admin && session.user?.role !== 'ADMIN') return '/admin/dashboard'
    return
  }
  const activities = to.path === '/activities'
  const personal = activities && (to.query.scope === 'mine' || to.query.scope === 'joined')
  if (to.meta.guest) {
    if (session.user) return '/'
    session.prompt(undefined, '', to.path === '/register')
    return (from.matched.length && !from.meta.staff) ? false : '/'
  }
  if (!session.user && (to.meta.student || personal)) {
    const hint = to.path === '/notices' ? '登录后查看我的消息' : to.path === '/orders' ? '登录后查看我的预约'
      : personal ? (to.query.scope === 'mine' ? '登录后查看我的申报' : '登录后查看我的报名') : '登录后申报校园活动'
    session.prompt(hint, to.fullPath)
    // 保留当前页面和筛选条件，直接打开受限链接时先显示可公开访问的页面。
    if (from.matched.length && !from.meta.staff) return false
    return to.path.startsWith('/activities') ? '/activities' : '/'
  }
})
router.afterEach((to, _from, failure) => {
  if (failure) return
  document.title = to.meta.staff ? '跃动校园 · 管理后台' : '跃动校园 · 体育场地预约'
})
createApp(App).use(createPinia()).use(router).mount('#app')
