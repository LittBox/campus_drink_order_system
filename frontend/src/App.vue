<template>
  <header class="top">
    <RouterLink to="/" class="brand">校园饮品订单系统</RouterLink>
    <nav>
      <RouterLink to="/">首页</RouterLink
      ><RouterLink to="/ordering">顾客点单</RouterLink
      ><RouterLink to="/dashboard">店内看板</RouterLink>
    </nav>
  </header>
  <main class="page"><RouterView /></main>
</template>
