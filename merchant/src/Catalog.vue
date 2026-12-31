<script setup lang="ts">
import { ref, computed } from "vue";
import { Plus, Search, X } from "lucide-vue-next";
import { ElSwitch } from "element-plus";
import "element-plus/es/components/switch/style/css";
import { api, notify, useLoad, type Stock, type Kind } from "./api";
import { money, picture } from "./common";
const stock = ref<Record<Kind, Stock[]>>({ drinks: [], toppings: [] }),
  search = ref(""),
  category = ref(""),
  status = ref(-1);
const kind = ref<Kind>("drinks"),
  draft = ref<Stock>(),
  saving = ref(false);
const categories = computed(() => [
  ...new Set(stock.value.drinks.map((d) => d.category)),
]);
const matched = computed(() =>
  stock.value.drinks.filter(
    (d) =>
      d.name.includes(search.value.trim()) &&
      (!category.value || category.value === d.category),
  ),
);
const shown = computed(() =>
  matched.value.filter((d) => status.value === -1 || d.status === status.value),
);
const { load } = useLoad(api.menu, (v) => {
  stock.value = v;
});
function edit(k: Kind, d?: Stock) {
  kind.value = k;
  draft.value = d
    ? { ...d }
    : {
        name: "",
        status: 1,
        ...(k === "drinks" ? { category: "奶茶", basePrice: 0 } : { price: 0 }),
      };
}
function selected(k: Kind, d: Stock) {
  return draft.value?.id === d.id && kind.value === k;
}
async function save(k: Kind, d: Stock, toggle = false) {
  if (saving.value) return;
  saving.value = true;
  try {
    const saved = await api.save(
      k,
      toggle ? { ...d, status: 1 - d.status } : d,
    );
    if (!toggle) {
      edit(k, saved);
      category.value = "";
      search.value = "";
      status.value = -1;
    } else if (selected(k, d) && draft.value) draft.value.status = saved.status;
    notify(toggle ? (saved.status ? "已上架" : "已下架") : "保存成功");
    await load();
  } catch (e) {
    notify((e as Error).message);
  } finally {
    saving.value = false;
  }
}
async function upload(e: Event) {
  const input = e.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = "";
  if (!file || !draft.value) return;
  if (file.size > 2 * 1024 * 1024) return notify("图片不能超过 2 MB");
  const target = draft.value;
  saving.value = true;
  try {
    target.image = await api.image(file);
  } catch (e) {
    notify((e as Error).message);
  } finally {
    saving.value = false;
  }
}
</script>
<template>
  <div class="split" :class="{ closed: !draft }">
    <div>
      <div class="tools">
        <label class="search"
          ><Search :size="19" /><input
            type="search"
            placeholder="搜索饮品名称"
            v-model="search"
        /></label>
        <select v-model="category" aria-label="饮品分类">
          <option value="">全部分类</option>
          <option v-for="c in categories" :key="c">{{ c }}</option></select
        ><button class="outline push" @click="edit('drinks')">
          <Plus :size="17" />新增饮品
        </button>
      </div>
      <div class="tabs">
        <button
          v-for="(s, i) in ['全部', '已上架', '已下架']"
          :key="i"
          :class="{ on: status === [-1, 1, 0][i] }"
          @click="status = [-1, 1, 0][i]"
        >
          {{ s }}　{{
            i
              ? matched.filter((d) => d.status === 2 - i).length
              : matched.length
          }}
        </button>
      </div>
      <table class="list products">
        <thead>
          <tr>
            <th>饮品</th>
            <th>分类</th>
            <th>基础价</th>
            <th>上架</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="d in shown"
            :key="d.id"
            :class="{ chosen: selected('drinks', d) }"
          >
            <td>
              <button @click="edit('drinks', d)">
                <img :src="picture(d.id, d.image)" alt="" /><b>{{ d.name }}</b>
              </button>
            </td>
            <td>{{ d.category }}</td>
            <td>
              <b>{{ money(d.basePrice!) }}</b>
            </td>
            <td>
              <ElSwitch
                :model-value="!!d.status"
                :disabled="saving"
                :aria-label="d.name + '上架'"
                @change="save('drinks', d, true)"
              />
            </td>
            <td><button @click="edit('drinks', d)">编辑</button></td>
          </tr>
        </tbody>
      </table>
      <p v-if="!shown.length" class="empty">暂无符合条件的饮品</p>
      <div class="row heading">
        <h2>配料管理</h2>
        <button @click="edit('toppings')"><Plus :size="17" />新增配料</button>
      </div>
      <table>
        <thead>
          <tr>
            <th>配料名称</th>
            <th>每份加价</th>
            <th>上架</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr
            v-for="d in stock.toppings"
            :key="d.id"
            :class="{ chosen: selected('toppings', d) }"
          >
            <td>
              <b>{{ d.name }}</b>
            </td>
            <td>{{ money(d.price!) }}</td>
            <td>
              <ElSwitch
                :model-value="!!d.status"
                :disabled="saving"
                :aria-label="d.name + '上架'"
                @change="save('toppings', d, true)"
              />
            </td>
            <td><button @click="edit('toppings', d)">编辑</button></td>
          </tr>
        </tbody>
      </table>
      <p class="muted">每杯饮品的每种配料限选一份。</p>
    </div>
    <form
      v-if="draft"
      class="panel pane editor"
      @submit.prevent="save(kind, draft)"
    >
      <div class="row">
        <h3>
          {{ draft.id ? "编辑" : "新增"
          }}{{ kind === "drinks" ? "饮品" : "配料" }}
        </h3>
        <button type="button" aria-label="关闭" @click="draft = undefined">
          <X />
        </button>
      </div>
      <div class="upload" v-if="kind === 'drinks'">
        <img :src="picture(draft.id, draft.image)" alt="" />
        <div>
          <b>饮品图片</b
          ><label class="outline"
            >更换图片<input
              type="file"
              hidden
              accept="image/png,image/jpeg"
              @change="upload"
          /></label>
        </div>
      </div>
      <label
        >{{ kind === "drinks" ? "饮品" : "配料" }}名称<input
          required
          maxlength="50"
          v-model.trim="draft.name"
      /></label>
      <template v-if="kind === 'drinks'"
        ><label
          >饮品分类<input
            required
            list="categories"
            v-model.trim="draft.category"
            maxlength="30" /><datalist id="categories">
            <option v-for="c in categories" :key="c" :value="c" /></datalist
        ></label>
        <label
          >基础价（元）<input
            required
            type="number"
            min="0"
            max="99999999.99"
            step=".01"
            v-model.number="draft.basePrice" /></label
      ></template>
      <label v-else
        >每份加价（元）<input
          required
          type="number"
          min="0"
          max="99999999.99"
          step=".01"
          v-model.number="draft.price"
      /></label>
      <hr />
      <div class="row">
        在顾客菜单中上架<ElSwitch
          v-model="draft.status"
          :active-value="1"
          :inactive-value="0"
        />
      </div>
      <div class="row foot">
        <button class="outline" type="button" @click="draft = undefined">
          取消</button
        ><button class="green" :disabled="saving">保存修改</button>
      </div>
    </form>
  </div>
</template>
