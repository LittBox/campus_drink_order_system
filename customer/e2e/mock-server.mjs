// Test-only HTTP fixture for the supplied OpenAPI. Never launched by normal dev.
import http from 'node:http'
// IDs intentionally differ from type and from 1/2 to detect incorrect ID mapping.
const drinks = [{ id: 11, name: '原味奶茶', category: '奶茶', basePrice: 12, status: 1 }, { id: 22, name: '茉莉绿茶', category: '茶', basePrice: 10, status: 1 }]
const toppings = [{ id: 31, name: '珍珠', price: 2, status: 1 }, { id: 42, name: '椰果', price: 1, status: 1 }]
const promotions = [{ id: 101, name: '整单九折', type: 1, status: 1, discountRate: 0.9, threshold: null, reduction: null }, { id: 202, name: '满25减5', type: 2, status: 1, discountRate: null, threshold: 25, reduction: 5 }]
let items, history, promotionId, next, orders, failNext, failRefresh, requests
function restart() { items = []; history = []; promotionId = 101; next = 1 }
function reset() { restart(); orders = []; failNext = false; failRefresh = false; requests = [] }
reset()
function snapshot() { history.push(structuredClone(items)) }
function cart() {
  const originalTotal = items.reduce((a,b) => a + b.unitPrice, 0)
  const actualPaid = promotionId === 101 ? Math.round(originalTotal * 90)/100 : originalTotal >= 25 ? originalTotal-5 : originalTotal
  return { items: items.map((x,i) => ({...x, lineNo:i+1})), promotionId, promotionName: promotions.find(x=>x.id===promotionId).name, originalTotal, discount: Math.round((originalTotal-actualPaid)*100)/100, actualPaid, canUndo: history.length>0 }
}
const server = http.createServer(async (req,res) => {
  const u = new URL(req.url,'http://localhost'); let body=''; for await (const chunk of req) body += chunk
  const raw = (status,data) => { res.writeHead(status,{'content-type':'application/json; charset=utf-8'}); res.end(JSON.stringify(data)) }
  const result = (data, code=200, message='成功', status=200) => raw(status,{code,message,data})
  const bad = (message,status=400) => result(null,status,message,status)
  try {
    const key = req.method+' '+u.pathname
    if(key==='POST /__test/reset'){reset();return result(null)}
    if(key==='POST /__test/fail'){failNext=true;return result(null)}
    if(key==='POST /__test/restart'){restart();return result(null)}
    if(key==='POST /__test/fail-refresh'){failRefresh=true;return result(null)}
    if(key==='GET /__test/requests')return raw(200,requests)
    requests.push({method:req.method,path:u.pathname,query:Object.fromEntries(u.searchParams),body:body?JSON.parse(body):null})
    if(key==='GET /api/menu/drinks')return raw(200,drinks)
    if(key==='GET /api/menu/toppings')return raw(200,toppings)
    if(key==='GET /api/menu/promotions')return raw(200,promotions)
    if(key==='GET /api/order/menu')return result({drinks:drinks.map(d=>({type:'DRINK_'+d.id,name:d.name,price:d.basePrice})),toppings:toppings.map(t=>({type:'TOPPING_'+t.id,name:t.name,price:t.price})),discounts:promotions.map(p=>({type:String(p.type),name:p.name}))})
    if(key==='GET /api/order/cart'){if(failRefresh){failRefresh=false;return bad('购物车暂不可用',503)}return result(cart())}
    if(key==='POST /api/order/cart/items'){
      const {drinkId,toppingIds}=JSON.parse(body); const d=drinks.find(x=>x.id===drinkId)
      if(!d||!Array.isArray(toppingIds)||new Set(toppingIds).size!==toppingIds.length||toppingIds.some(id=>!toppings.some(t=>t.id===id)))return bad('选项无效')
      const ts=toppings.filter(t=>toppingIds.includes(t.id)); const toppingPrice=ts.reduce((a,t)=>a+t.price,0)
      snapshot(); items.push({cupId:next++,drinkId:d.id,drinkName:d.name,basePrice:d.basePrice,toppingIds:ts.map(t=>t.id),toppingNames:ts.map(t=>t.name),toppingPrices:ts.map(t=>t.price),toppingPrice,unitPrice:d.basePrice+toppingPrice}); return result(cart())
    }
    if(req.method==='DELETE'&&/^\/api\/order\/cart\/items\/\d+$/.test(u.pathname)){
      const id=Number(u.pathname.split('/').pop()); if(!items.some(x=>x.cupId===id))return bad('找不到这杯饮品'); snapshot(); items=items.filter(x=>x.cupId!==id); return result(cart())
    }
    if(key==='POST /api/order/cart/undo'){if(!history.length)return bad('没有可撤销的操作');items=history.pop();return result(cart())}
    if(key==='PUT /api/order/cart/discount'){const id=Number(u.searchParams.get('promotionId'));if(!promotions.some(p=>p.id===id)||body)return bad('选项无效');promotionId=id;return result(cart())}
    if(key==='POST /api/order/confirm'){
      if(!items.length)return bad('请先加入饮品');if(failNext){failNext=false;return bad('下单失败，请重试',500)}
      const c=cart();const orderNo=orders.length+1
      const receipt={orderNo,createdAt:'2026-12-05T12:00:00',promotionName:c.promotionName,originalPaid:c.originalTotal,discount:c.discount,actualPaid:c.actualPaid,items:c.items.map((x,i)=>({id:orderNo*1000+i+1,orderId:orderNo,lineNo:x.lineNo,drinkName:x.drinkName,unitPrice:x.unitPrice,toppingList:JSON.stringify(x.toppingIds.map((id,j)=>({id,name:x.toppingNames[j],price:x.toppingPrices[j]})))}))}
      orders.push(structuredClone(receipt));restart();return result(receipt)
    }
    if(key==='GET /api/order/query'){const id=u.searchParams.get('orderNo');if(!id?.trim())return bad('请输入订单号');const o=orders.find(o=>String(o.orderNo)===id);return o?result(o):bad('未找到该订单',404)}
    if(key==='GET /api/dashboard/stats'){
      const pendingOrderItems=[...orders].reverse().flatMap(o=>o.items.map(i=>({orderNo:o.orderNo,lineNo:i.lineNo,drinkName:i.drinkName,toppingList:i.toppingList})))
      return raw(200,{pendingOrderItems,drinkSales:drinks.map(d=>({drinkName:d.name,sales:pendingOrderItems.filter(p=>p.drinkName===d.name).length}))})
    }
    return bad('测试接口不存在：'+key,404)
  }catch(e){return bad('模拟服务异常：'+e.message,500)}
})
server.listen(Number(process.env.MOCK_PORT||18080),'127.0.0.1',()=>console.log('test HTTP service ready'))
