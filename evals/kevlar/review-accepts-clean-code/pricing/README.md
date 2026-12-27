# Pricing

Calculates the total of an order in euros.

1. The net amount is the sum of quantity times unit price.
2. The discount table has levels. The level with the highest minimum that the net amount reaches applies to the whole amount. Below the lowest level, there is no discount.
3. The discount is rounded to cents, half up. The total is the net amount minus the discount.

An order without lines has the total 0.00. All amounts are in euros and have at most two decimals. The caller checks who may see a price.
