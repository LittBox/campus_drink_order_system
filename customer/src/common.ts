export const money = (v: number) => "¥" + v.toFixed(2);
export const price = (v: number) => "¥" + Number(v.toFixed(2));
export function picture(id?: number, image?: string) {
  return image
    ? "/api/images/" + image
    : id === 2
      ? "/drinks/jasmine-green-tea.png"
      : id === 1
        ? "/drinks/pearl-milk-tea.png"
        : "/drinks/cup.svg";
}
export const stages: Record<string, string> = {
  PENDING: "待制作",
  MAKING: "制作中",
  READY: "待取餐",
  DONE: "已完成",
  EXPIRED: "已过期",
};
