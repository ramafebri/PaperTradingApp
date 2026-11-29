# Mobile Experience Specification

## ADDED Requirements

### Requirement: Trade screen layout and open orders

The Trade screen SHALL place the order form and a stacked order book side by side, with the open-orders section below. The open-orders section SHALL list each resting order with side, limit price, BTC quantity, USD value, and Modify and Cancel actions, SHALL offer Cancel all, and SHALL show an empty state when no order rests.

#### Scenario: Resting order listed

- **WHEN** an open limit order exists
- **THEN** the open-orders section lists its side, limit price, BTC quantity, and USD value
- **AND** it offers Modify and Cancel

#### Scenario: Cancel all

- **WHEN** the user taps Cancel all
- **THEN** every open order is cancelled and its reservation released
- **AND** the section shows its empty state

#### Scenario: No open orders

- **WHEN** no limit order rests
- **THEN** the open-orders section shows an empty state instead of a list

#### Scenario: Restart

- **WHEN** the process restarts with resting orders
- **THEN** those orders are listed again from persisted state
