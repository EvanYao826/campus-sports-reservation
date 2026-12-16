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

const router = createRouter({
  history: createWebHashHistory(),
  routes: [
    { path: '/', component: Venues },
    { path: '/orders', component: Orders },
    { path: '/admin', component: Admin },
    { path: '/:pathMatch(.*)*', redirect: '/' }
  ],
  scrollBehavior: () => ({ top: 0 })
})
createApp(App).use(createPinia()).use(router).mount('#app')
