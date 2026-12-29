---
navigation:
  parent: "category-games.md"
  title: "Plinko"
  icon: "minecraft:slime_ball"
  position: 230
---

# Plinko

<ItemImage id="minecraft:slime_ball" scale="2" />

Plinko根据筹码最终到达的底部槽结算。槽位标签显示其派彩倍率。

## 释放筹码

1. 设置虚拟下注额、行数及风险等级。检查所选设置下底部槽显示的倍率。
2. 开始投放。筹码的路径是动画；最终落下的槽位决定回合结算。
3. 比较显示的结果与下注额，并在历史中查看已结算回合。

## 查看落点派彩

对于一枚筹码，倍率小于 1 时返回金额低于下注额，1 时返回下注额，大于 1 时返回更多。100 球选项会发射一批筹码，并收取 99 球的下注额。

单个筹码仍使用原有 200 ms 间隔，最多可同时有 30 枚单个筹码在途。设置的博彩共享冷却时间只会在这组最后一枚筹码结算后开始，不会打断正在进行的连续投放。

## 相关内容

[游戏玩法](games.md)

[游戏](category-games.md)
