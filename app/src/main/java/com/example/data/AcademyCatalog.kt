package com.example.data

import com.example.model.LearnLesson
import com.example.model.QuizQuestion

object AcademyCatalog {
    val lessons = listOf(
        LearnLesson(
            id = "lesson_candlesticks",
            title = "1. Reading Candlesticks & Price Action",
            category = "Chart Basics",
            readTime = "2 min",
            summary = "Candlesticks reveal who won the battle between buyers (bulls) and sellers (bears) during each time interval.",
            keyPoints = listOf(
                "Green Candle: Closing price ended higher than the Opening price (buyers in control).",
                "Red Candle: Closing price ended lower than the Opening price (sellers pushed price down).",
                "Wicks (Shadows): Show the highest and lowest price tested—long lower wicks often signal strong buying support."
            ),
            proTip = "Switch between Line and Candlestick view inside any stock's trade sheet to spot wicks before placing a trade!"
        ),
        LearnLesson(
            id = "lesson_risk_2pct",
            title = "2. The 2% Risk Rule & Position Sizing",
            category = "Risk Management",
            readTime = "2 min",
            summary = "Surviving volatile markets matters more than hitting one lucky jackpot. Smart traders size each trade carefully.",
            keyPoints = listOf(
                "Never put all $10,000 into a single stock—diversify across 4 to 6 sectors like Banking, IT, Auto, and Pharma.",
                "Limit potential loss on any single trade to 1%–3% of your total portfolio equity.",
                "High-Beta stocks (like Auto & NBFCs) swing faster than defensive FMCG stocks like ITC."
            ),
            proTip = "Check each stock's Beta badge in the Market tab—higher Beta means bigger swings and higher risk!"
        ),
        LearnLesson(
            id = "lesson_stop_loss",
            title = "3. Stop-Loss & Take-Profit Automation",
            category = "Order Types",
            readTime = "2 min",
            summary = "Emotions ruin trades when prices crash or spike. Pre-setting exit rules protects your capital automatically.",
            keyPoints = listOf(
                "Stop-Loss (SL): Automatically sells your shares if price drops by your chosen limit (e.g. -5% or -10%).",
                "Take-Profit (TP): Locks in gains automatically when a rally hits your target (e.g. +10% or +25%).",
                "Aim for at least a 1:2 Risk-to-Reward ratio (risking -5% to target +10%)."
            ),
            proTip = "In High Risk 2.5x mode, always attach a Stop-Loss chip when buying leveraged positions!"
        ),
        LearnLesson(
            id = "lesson_leverage",
            title = "4. Margin & Leverage (2x / 5x) Dangers",
            category = "High Risk",
            readTime = "3 min",
            summary = "Leverage lets you control more stock with less cash—but losses multiply at the exact same speed as profits.",
            keyPoints = listOf(
                "1x (Cash): Safe spot trading—you can never lose more than the cash you put in.",
                "5x Leverage: A +4% stock move gives you +20% return, but a -17% drop triggers Auto-Liquidation!",
                "Never use 5x leverage without a tight Stop-Loss."
            ),
            proTip = "Try 2x or 5x on a small $200 trade first to feel how fast margin equity moves during live ticks."
        ),
        LearnLesson(
            id = "lesson_indian_market",
            title = "5. Understanding NSE, BSE, NIFTY & SENSEX",
            category = "Indian Market",
            readTime = "2 min",
            summary = "India's stock market runs on two primary exchanges—NSE and BSE—tracked by benchmark indices.",
            keyPoints = listOf(
                "NIFTY 50 tracks the 50 largest, most liquid Indian companies on the NSE.",
                "SENSEX tracks 30 flagship blue-chip companies on the Bombay Stock Exchange (BSE).",
                "In this simulator, Indian ₹ prices are converted to Fake USD ($) so you can practice with a $10,000 bankroll."
            ),
            proTip = "Watch NIFTY 50 at the top of the Market tab—when the broad index rallies, most large-cap stocks follow!"
        ),
        LearnLesson(
            id = "lesson_valuation",
            title = "6. P/E Ratio, Blue Chips & Sector Cycles",
            category = "Fundamentals",
            readTime = "3 min",
            summary = "Price alone doesn't tell you if a stock is cheap or expensive. Compare valuation and sector momentum.",
            keyPoints = listOf(
                "P/E Ratio (Price-to-Earnings): Shows how much investors pay per dollar/rupee of profit.",
                "Banks & NBFCs react strongly to RBI interest rate decisions.",
                "IT Giants (TCS, Infosys, Wipro) move with US tech spending and USD/INR currency shifts."
            ),
            proTip = "Watch the Breaking Market News strip—news catalysts directly shift sector momentum!"
        ),
        LearnLesson(
            id = "lesson_psychology",
            title = "7. Mastering FOMO & Revenge Trading",
            category = "Psychology",
            readTime = "2 min",
            summary = "The biggest enemy of a new trader isn't the market—it's impulsive reactions after a win or loss.",
            keyPoints = listOf(
                "FOMO (Fear Of Missing Out): Chasing a stock after it already jumped +8% often traps you at the top.",
                "Revenge Trading: Doubling down with 5x leverage right after a loss usually deepens the drawdown.",
                "Take breaks, review your Trade History ledger, and stick to a calm plan."
            ),
            proTip = "If you get stopped out twice in a row, switch Risk Mode back to Balanced and reassess."
        )
    )

    val quizQuestions = listOf(
        QuizQuestion(
            id = "q_candle",
            question = "What does a tall green candlestick with a long lower wick usually indicate?",
            options = listOf(
                "Buyers rejected lower prices and closed strong",
                "The market is closed for the weekend",
                "The company went bankrupt",
                "Sellers dominated until the final second"
            ),
            correctIndex = 0,
            explanation = "A long lower wick shows price dipped early, then strong buyer demand pushed it back up to close green."
        ),
        QuizQuestion(
            id = "q_leverage",
            question = "If you buy a stock with 5x leverage and the stock drops 10%, what happens to your margin?",
            options = listOf(
                "Your margin drops 2%",
                "Your margin drops 10%",
                "Your margin drops 50%",
                "Nothing changes until next month"
            ),
            correctIndex = 2,
            explanation = "Leverage multiplies every price move! 5x leverage turns a -10% stock dip into a -50% hit on your margin."
        ),
        QuizQuestion(
            id = "q_stoploss",
            question = "Why do disciplined traders attach a Stop-Loss order when entering a risky trade?",
            options = listOf(
                "To guarantee profits on every trade",
                "To automatically cap maximum downside loss",
                "To avoid paying brokerage taxes",
                "To freeze the stock price"
            ),
            correctIndex = 1,
            explanation = "A Stop-Loss exits the trade automatically at a predefined loss threshold, protecting your $10,000 capital."
        ),
        QuizQuestion(
            id = "q_nifty",
            question = "What does the NIFTY 50 index represent?",
            options = listOf(
                "50 cryptocurrency tokens in Asia",
                "50 major Indian companies listed on the NSE",
                "50 US technology startups",
                "50 government savings bonds"
            ),
            correctIndex = 1,
            explanation = "NIFTY 50 is India's benchmark equity index tracking 50 leading companies across key sectors on the NSE."
        ),
        QuizQuestion(
            id = "q_risk_reward",
            question = "Which setup represents a healthy 1:2 Risk-to-Reward ratio?",
            options = listOf(
                "Stop-Loss at -10%, Take-Profit at +5%",
                "Stop-Loss at -5%, Take-Profit at +10%",
                "No Stop-Loss, Take-Profit at +2%",
                "All-in 5x leverage with no plan"
            ),
            correctIndex = 1,
            explanation = "Risking 5% to potentially earn 10% gives a 1:2 ratio, meaning you stay profitable even if only half your trades win."
        ),
        QuizQuestion(
            id = "q_fomo",
            question = "What is 'Revenge Trading'?",
            options = listOf(
                "Diversifying across Banking and Pharma",
                "Taking impulsive oversized trades to win back a recent loss",
                "Setting a Take-Profit target",
                "Practicing in paper trading mode"
            ),
            correctIndex = 1,
            explanation = "Revenge trading is an emotional trap where traders take reckless risks right after a loss—often leading to liquidation."
        )
    )
}
