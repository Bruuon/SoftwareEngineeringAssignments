import { createRouter, createWebHistory } from 'vue-router'

import LoginView from '../views/auth/LoginView.vue'
import RegisterView from '../views/auth/RegisterView.vue'
import MerchantRegisterView from '../views/auth/MerchantRegisterView.vue'
import CustomerLayout from '../layouts/CustomerLayout.vue'
import MerchantLayout from '../layouts/MerchantLayout.vue'
import AdminLayout from '../layouts/AdminLayout.vue'

const refundCase = () => import('../views/refund/RefundCaseView.vue')

const routes = [
  { path: '/', redirect: '/login' },
  { path: '/login', component: LoginView },
  { path: '/register', component: RegisterView },
  { path: '/merchant/register', component: MerchantRegisterView },

  // 顾客端（嵌套布局）
  {
    path: '/customer',
    component: CustomerLayout,
    children: [
      { path: 'assistant', component: () => import('../views/customer/AssistantView.vue') },
      { path: 'wallet', component: () => import('../views/customer/WalletView.vue') },
      { path: '', redirect: '/customer/shops' },
      { path: 'shops', component: () => import('../views/customer/ShopListView.vue') },
      { path: 'shops/:shopId', component: () => import('../views/customer/ShopDetailView.vue') },
      { path: 'food-map', component: () => import('../views/customer/FoodMapView.vue') },
      { path: 'cart', component: () => import('../views/customer/CartView.vue') },
      { path: 'checkout/:shopId', component: () => import('../views/customer/PaymentView.vue') },
      { path: 'orders', component: () => import('../views/customer/OrderListView.vue') },
      { path: 'orders/:id', component: () => import('../views/customer/OrderDetailView.vue') },
      { path: 'orders/:id/refund', name: 'customer-refund', component: refundCase, props: { audience: 'customer' } },
      { path: 'profile', component: () => import('../views/customer/ProfileView.vue') },
      { path: 'address', component: () => import('../views/customer/AddressView.vue') },
      { path: 'coupons', component: () => import('../views/customer/CouponView.vue') }
    ]
  },

  // 商家端（嵌套布局）
  {
    path: '/merchant',
    component: MerchantLayout,
    children: [
      { path: 'analytics', component: () => import('../views/merchant/AnalyticsView.vue') },
      { path: 'wallet', component: () => import('../views/merchant/MerchantWalletView.vue') },
      { path: '', redirect: '/merchant/shops' },
      { path: 'shops', component: () => import('../views/merchant/ShopManageView.vue') },
      { path: 'categories', component: () => import('../views/merchant/CategoryManageView.vue') },
      { path: 'dishes', component: () => import('../views/merchant/DishManageView.vue') },
      { path: 'setmeals', component: () => import('../views/merchant/SetmealManageView.vue') },
      { path: 'orders', component: () => import('../views/merchant/OrderManageView.vue') },
      { path: 'orders/:id/refund', name: 'merchant-refund', component: refundCase, props: { audience: 'merchant' } },
      { path: 'coupons', component: () => import('../views/merchant/ShopCouponView.vue') }
    ]
  },

  // 管理端
  { path: '/admin/login', component: () => import('../views/admin/AdminLoginView.vue') },
  {
    path: '/admin',
    component: AdminLayout,
    children: [
      { path: 'wallet-rules', component: () => import('../views/admin/WalletRuleView.vue') },
      { path: 'point-rules', component: () => import('../views/admin/PointRuleView.vue') },
      { path: 'api-alerts', component: () => import('../views/admin/ApiAlertView.vue') },
      { path: '', redirect: '/admin/merchants' },
      { path: 'merchants', component: () => import('../views/admin/MerchantAuditView.vue') },
      { path: 'shops', component: () => import('../views/admin/ShopAuditView.vue') },
      { path: 'refunds', component: () => import('../views/admin/RefundAppealView.vue') },
      { path: 'refunds/:id', name: 'platform-refund', component: refundCase, props: { audience: 'platform' } },
      { path: 'accounts', component: () => import('../views/admin/AccountManageView.vue') },
      { path: 'coupon-templates', component: () => import('../views/admin/CouponTemplateView.vue') }
    ]
  },

  { path: '/:pathMatch(.*)*', redirect: '/login' },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) {
      return savedPosition
    }
    if (to.path !== from.path && (window.scrollY || window.scrollX)) {
      return { top: 0, left: 0 }
    }
  },
})

export default router
