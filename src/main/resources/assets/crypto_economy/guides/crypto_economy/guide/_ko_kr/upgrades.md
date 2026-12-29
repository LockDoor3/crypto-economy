---
navigation:
  parent: "category-hardware.md"
  title: "업그레이드 카드"
  icon: "crypto_economy:upgrade_energy"
  position: 60
item_ids:
  - "crypto_economy:upgrade_energy"
  - "crypto_economy:upgrade_muffling"
  - "crypto_economy:upgrade_speed"
---

# 업그레이드 카드

<Row>
  <ItemImage id="crypto_economy:upgrade_energy" scale="2" />

  <ItemImage id="crypto_economy:upgrade_muffling" scale="2" />

  <ItemImage id="crypto_economy:upgrade_speed" scale="2" />
</Row>

업그레이드 카드는 기존 기계를 변경합니다. 채굴기 생산에 필요한 GPU나 카세트를 대체하지 않습니다.

## 문제에 맞는 업그레이드 선택

| 카드 | 선택해야 할 상황 |
| --- | --- |
| 속도 | 여유 전력이 있고 생산량을 늘리려는 경우 |
| 효율 | 전력 소비가 제약인 경우 |
| 소음 억제 | 조용한 작동을 원하는 경우 |

기본 서버 설정에서 각 속도 카드는 기본 해시율의 2%를 추가합니다. 기본 채굴기와 ASIC은 최대 64개, 서버 채굴기는 최대 96개를 받습니다. 세 기계 모두 카드 65–80개는 각각 기본 전력 배율에 5%포인트(주황색), 카드 81개 이상은 각각 10%포인트(빨간색)를 추가합니다. 모든 카드는 같은 설정된 해시율 증가량을 제공합니다. 최대 16개의 효율 카드는 설정된 단계(기본 2%)마다 소비를 줄입니다.

## 묶음을 손으로 설치하기

카드를 들고 기본 채굴기, 서버 채굴기 또는 ASIC에 Shift + 우클릭하세요. 작동 중에도 가능합니다. 들어갈 수 있는 수량만 삽입되며 나머지는 손에 남습니다.

## 속도를 더 추가하기 전

먼저 사용 가능한 FE와 모듈 마모 상태를 확인하세요. 변경 전후 기계에 표시된 요구 전력을 비교하세요. 전력이 계속 끊기면 속도를 높여도 큰 도움이 되지 않습니다.

<RecipesFor id="crypto_economy:upgrade_energy" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_muffling" fallbackText="" />

<RecipesFor id="crypto_economy:upgrade_speed" fallbackText="" />


## 네더라이트 용량

기본 한도에서 최초 소유자가 획득한 네더라이트 채굴은 기본 채굴기와 ASIC의 속도 카드 한도를 64개에서 96개로, 서버 채굴기는 96개에서 128개로 늘립니다. 기계를 처음 설치할 때 소유권을 저장하며 일반적인 제거/재설치 또는 이전에도 유지됩니다. 고정 기본 배터리는 기본 / ASIC / 서버의 경우 각각 35,000 / 20,000 / 150,000 FE로 보상과 관계없습니다. [업적](achievements.md)를 참조하세요.

## 관련 문서

- [ASIC ROCK](asic.md)

[하드웨어](category-hardware.md)
