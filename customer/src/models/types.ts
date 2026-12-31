// View-facing models. IDs are real backend IDs, not MenuDTO.type.
export interface Option {
  image?: string;
  id: number;
  name: string;
}
export interface PricedOption extends Option {
  price: number;
}
export interface Menu {
  drinks: PricedOption[];
  toppings: PricedOption[];
  promotions: Option[];
}
export interface Cup {
  cupId: number;
  lineNo: number;
  drinkId: number;
  drinkName: string;
  basePrice: number;
  toppingIds: number[];
  toppingNames: string[];
  toppingPrices: number[];
  toppingPrice: number;
  unitPrice: number;
}
export interface Amounts {
  originalPaid: number;
  discount: number;
  actualPaid: number;
}
export interface Cart extends Amounts {
  revision?: string;
  items: Cup[];
  promotionId: number;
  promotionName: string;
  canUndo: boolean;
  canRedo: boolean;
}
export interface ToppingSnapshot {
  id: number;
  name: string;
  price: number;
}
export interface ReceiptItem {
  drinkId?: number;
  image?: string;
  id: number;
  orderId: number;
  lineNo: number;
  drinkName: string;
  unitPrice: number;
  toppings: ToppingSnapshot[];
  toppingNames: string[];
}
export interface Receipt extends Amounts {
  stage: string;
  id: string;
  createdAt: string;
  promotionName: string;
  items: ReceiptItem[];
}
export interface Pending {
  orderId: string;
  lineNo: number;
  drinkName: string;
  toppingNames: string[];
}
export interface Sale {
  drinkName: string;
  count: number;
}
export interface Dashboard {
  pending: Pending[];
  sales: Sale[];
}
export type AddCupRequest = { drinkId: number; toppingIds: number[] };
