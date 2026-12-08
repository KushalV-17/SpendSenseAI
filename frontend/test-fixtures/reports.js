export const period={from:'2026-11-01',to:'2026-11-30',timeZone:'Asia/Kolkata',calendarDays:30};
export const totals={income:'1500.30',expenses:'350.40',refunds:'20.00',netSavings:'1149.90',savingsRate:'76.64',transfers:'999.99',reversals:'15.00',unknownAmount:'77.77',transactionCount:9};
export function reportFixture(route){
 const overview={currency:'INR',period,totals,coverage:{observedTransactionDays:7,calendarDays:30,manualTransactions:9,csvTransactions:0,warnings:['Observed records do not prove complete account coverage.']},definition:'Income minus gross expenses. Refunds and transfers excluded.',refundAdjustmentNotice:'Refunds are unlinked and separately reported.'};
 const items={
 overview,
 'expense-breakdown':{totalAmount:'350.40',categories:[{categoryId:'grocery',categoryName:'Groceries',amount:'300.15',count:2,percentage:'85.66'},{categoryId:null,categoryName:'Uncategorised',amount:'50.25',count:1,percentage:'14.34'}]},
 'income-breakdown':{totalAmount:'1500.30',categories:[{categoryId:'salary',categoryName:'Salary',amount:'1500.30',count:2}]},
 'monthly-trend':{months:[{month:'2026-11',period,totals}]},
 'top-merchants':{merchants:[{merchantKey:'market',merchantName:'Market',amount:'300.15',count:2},{merchantKey:null,merchantName:'Unknown merchant',amount:'50.25',count:1}],remainderAmount:'0.00',remainderCount:0},
 'top-expenses':{transactions:[{id:'exp',date:'2026-11-15',description:'Synthetic shop',amount:'200.10'}],remainderAmount:'150.30',remainderCount:2},
 uncategorised:{pendingCount:6,needsReviewCount:2,uncategorisedCount:5,unknownCount:1,definition:'Pending groups overlap.'},
 'period-comparison':{current:overview,previous:{period:{...period,from:'2026-10-01',to:'2026-10-31'}},comparisonMode:'PREVIOUS_CALENDAR_MONTHS',changes:Object.fromEntries(['income','expenses','netSavings'].map(k=>[k,{percentageChange:k==='netSavings'?'14.99':'-24.99'}])),savingsRate:{percentagePointChange:'26.64'}}
 };
 return structuredClone(items[route]);
}
export const recent={content:[{id:'recent',transactionDate:'2026-11-30',description:'Synthetic salary',type:'INCOME',amount:'500.20',currency:'INR'}],totalElements:1,totalPages:1,last:true};
