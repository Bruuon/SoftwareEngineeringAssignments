import { createRouter, createWebHistory } from 'vue-router'

import LoginView from '../views/auth/LoginView.vue'
import RegisterView from '../views/auth/RegisterView.vue'
import MerchantRegisterView from '../views/auth/MerchantRegisterView.vue'
import CustomerHomeView from '../views/customer/CustomerHomeView.vue'
import MerchantHomeView from '../views/merchant/MerchantHomeView.vue'

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', component: LoginView },
  { path: '/register', component: RegisterView },
  { path: '/merchant/register', component: MerchantRegisterView },

  // 顾客端
  { path: '/customer', component: CustomerHomeView },
  { path: '/customer/shops', component: () => import('../views/customer/ShopListView.vue') },
  { path: '/customer/cart', component: () => import('../views/customer/CartView.vue') },
  { path: '/customer/orders', component: () => import('../views/customer/OrderListView.vue') },
  { path: '/customer/address', component: () => import('../views/customer/AddressView.vue') },

  // 商家端
  { path: '/merchant', component: MerchantHomeView },

  { path: '/:pathMatch(.*)*', redirect: '/login' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
})

export default router