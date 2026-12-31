import { ref, onMounted } from "vue";
import { api, message } from "../api";
import type { Dashboard } from "../models/types";
export function useDashboard() {
  const data = ref<Dashboard | null>(null),
    busy = ref(false),
    error = ref("");
  async function load() {
    if (busy.value) return;
    busy.value = true;
    error.value = "";
    try {
      data.value = await api.dashboard();
    } catch (e) {
      error.value = message(e);
    } finally {
      busy.value = false;
    }
  }
  onMounted(load);
  return { data, busy, error, load };
}
