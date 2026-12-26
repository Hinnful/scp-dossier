//! The small expression language of [[#expr]] and [[#ifexpr]] (site: renderer/expression.py).
use ftml::data::ExpressionResult;
use std::borrow::Cow;

#[derive(Clone, Debug, PartialEq)]
enum V { N(f64), I(i64), S(String), B(bool) }

impl V {
    fn num(&self) -> Option<f64> {
        match self { V::N(x) => Some(*x), V::I(x) => Some(*x as f64), V::B(b) => Some(*b as i64 as f64), V::S(_) => None }
    }
    fn int(&self) -> Option<i64> { match self { V::I(x) => Some(*x), V::B(b) => Some(*b as i64), _ => None } }
    fn truthy(&self) -> bool { match self { V::S(s) => !s.is_empty(), v => v.num() != Some(0.0) } }
}

pub fn evaluate(e: &str) -> ExpressionResult<'static> {
    let chars: Vec<char> = e.chars().collect();
    let mut p = P { c: chars, i: 0, depth: 0 };
    let v = p.or();
    p.ws();
    match v {
        Some(v) if p.i == p.c.len() => match v {
            V::N(x) => ExpressionResult::Float(x),
            V::I(x) => ExpressionResult::Int(x),
            V::S(s) => ExpressionResult::String(Cow::Owned(s)),
            V::B(b) => ExpressionResult::Bool(b),
        },
        _ => ExpressionResult::None,
    }
}

struct P { c: Vec<char>, i: usize, depth: usize }

impl P {
    fn ws(&mut self) { while self.i < self.c.len() && self.c[self.i].is_whitespace() { self.i += 1 } }
    fn eat(&mut self, s: &str) -> bool {
        self.ws();
        let t: Vec<char> = s.chars().collect();
        if !self.c[self.i..].starts_with(&t) { return false }
        let end = self.i + t.len();
        if t[0].is_alphabetic() && self.c.get(end).map_or(false, |c| c.is_alphanumeric() || *c == '_') { return false }
        self.i = end;
        true
    }
    fn or(&mut self) -> Option<V> {
        self.depth += 1;
        if self.depth > 100 { return None }
        let mut a = self.and()?;
        while self.eat("or") { let b = self.and()?; a = V::B(a.truthy() || b.truthy()) }
        self.depth -= 1;
        Some(a)
    }
    fn and(&mut self) -> Option<V> {
        let mut a = self.cmp()?;
        while self.eat("and") { let b = self.cmp()?; a = V::B(a.truthy() && b.truthy()) }
        Some(a)
    }
    fn cmp(&mut self) -> Option<V> {
        let mut a = self.xor()?;
        let mut res: Option<bool> = None;
        loop {
            let op = ["==", "!=", "<=", ">=", "<", ">"].into_iter().find(|o| self.eat(o));
            let Some(op) = op else { break };
            let b = self.xor()?;
            let ord = match (&a, &b) {
                (V::S(x), V::S(y)) => Some(x.cmp(y)),
                _ => match (a.num(), b.num()) { (Some(x), Some(y)) => x.partial_cmp(&y), _ => None },
            };
            use std::cmp::Ordering::*;
            let r = match op {
                "==" => ord == Some(Equal),
                "!=" => ord != Some(Equal),
                "<" => ord? == Less, ">" => ord? == Greater,
                "<=" => ord? != Greater, _ => ord? != Less,
            };
            res = Some(res.unwrap_or(true) && r);
            a = b;
        }
        Some(res.map(V::B).unwrap_or(a))
    }
    fn xor(&mut self) -> Option<V> {
        let mut a = self.add()?;
        while self.eat("^") { let b = self.add()?; a = V::I(a.int()? ^ b.int()?) }
        Some(a)
    }
    fn add(&mut self) -> Option<V> {
        let mut a = self.mul()?;
        loop {
            if self.eat("+") {
                let b = self.mul()?;
                a = match (&a, &b) {
                    (V::S(x), V::S(y)) => V::S(format!("{x}{y}")),
                    _ => arith(&a, &b, i64::checked_add, |x, y| x + y)?,
                }
            } else if self.eat("-") { let b = self.mul()?; a = arith(&a, &b, i64::checked_sub, |x, y| x - y)? }
            else { return Some(a) }
        }
    }
    fn mul(&mut self) -> Option<V> {
        let mut a = self.unary()?;
        loop {
            if self.eat("*") { let b = self.unary()?; a = arith(&a, &b, i64::checked_mul, |x, y| x * y)? }
            else if self.eat("/") {
                let d = self.unary()?.num()?;
                if d == 0.0 { return None }
                a = V::N(a.num()? / d)
            } else { return Some(a) }
        }
    }
    fn unary(&mut self) -> Option<V> {
        if self.eat("-") { return Some(match self.unary()? { V::I(x) => V::I(-x), v => V::N(-v.num()?) }) }
        self.atom()
    }
    fn atom(&mut self) -> Option<V> {
        self.ws();
        let c = *self.c.get(self.i)?;
        if c == '(' { self.i += 1; let v = self.or()?; return if self.eat(")") { Some(v) } else { None } }
        if c == '"' || c == '\'' {
            self.i += 1;
            let mut s = String::new();
            while *self.c.get(self.i)? != c {
                if self.c[self.i] == '\\' { self.i += 1 }
                s.push(*self.c.get(self.i)?);
                self.i += 1;
            }
            self.i += 1;
            return Some(V::S(s));
        }
        let start = self.i;
        if c.is_ascii_digit() || c == '.' {
            while self.c.get(self.i).map_or(false, |c| c.is_ascii_digit() || *c == '.') { self.i += 1 }
            let s: String = self.c[start..self.i].iter().collect();
            return s.parse().map(V::I).ok().or_else(|| s.parse().map(V::N).ok());
        }
        while self.c.get(self.i).map_or(false, |c| c.is_alphanumeric() || *c == '_') { self.i += 1 }
        let name: String = self.c[start..self.i].iter().collect();
        match name.as_str() { "" => return None, "True" => return Some(V::B(true)), "False" => return Some(V::B(false)), _ => {} }
        if !self.eat("(") { return None }
        let mut a = vec![];
        if !self.eat(")") {
            loop { a.push(self.or()?); if self.eat(")") { break } if !self.eat(",") { return None } }
        }
        call(&name.to_lowercase(), &a)
    }
}

fn arith(a: &V, b: &V, i: fn(i64, i64) -> Option<i64>, f: fn(f64, f64) -> f64) -> Option<V> {
    match (a.int(), b.int()) { (Some(x), Some(y)) => i(x, y).map(V::I), _ => Some(V::N(f(a.num()?, b.num()?))) }
}

fn call(name: &str, a: &[V]) -> Option<V> {
    let n = |i: usize| a.get(i).and_then(V::num);
    let text = |i: usize| match a.get(i) { Some(V::S(s)) => Some(s.clone()), _ => None };
    Some(match name {
        "min" => a.iter().cloned().reduce(|x, y| if y.num() < x.num() { y } else { x })?,
        "max" => a.iter().cloned().reduce(|x, y| if y.num() > x.num() { y } else { x })?,
        "abs" => match a.first()? { V::I(x) => V::I(x.abs()), v => V::N(v.num()?.abs()) },
        "round" => { let k = 10f64.powf(n(1).unwrap_or(0.0)); V::N((n(0)? * k).round() / k) }
        "ceil" => V::I(n(0)?.ceil() as i64),
        "floor" => V::I(n(0)?.floor() as i64),
        "div" => { if n(1)? == 0.0 { return None } V::I((n(0)? / n(1)?).floor() as i64) }
        "random" => {
            use rand::Rng;
            let (lo, hi) = (a.first()?.int()?, a.get(1)?.int()?);
            if lo > hi { return None }
            V::I(rand::thread_rng().gen_range(lo..=hi))
        }
        "sqrt" => V::N(n(0)?.sqrt()),
        "pow" => V::N(n(0)?.powf(n(1)?)),
        "unset" => { let s = text(0).unwrap_or_default(); V::B(s.starts_with("%%") && s.ends_with("%%")) }
        "len" => V::I(text(0)?.chars().count() as i64),
        "lower" => V::S(text(0)?.to_lowercase()),
        "upper" => V::S(text(0)?.to_uppercase()),
        "substr" => {
            let s: Vec<char> = text(0)?.chars().collect();
            let l = s.len() as i64;
            let at = |i: i64| (if i < 0 { i + l } else { i }).clamp(0, l) as usize;
            let (from, to) = (at(a.get(1)?.int()?), a.get(2).map_or(Some(l as usize), |v| v.int().map(at))?);
            V::S(if from < to { s[from..to].iter().collect() } else { String::new() })
        }
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::evaluate;
    #[test]
    fn values() {
        for (e, r) in [("1+2*3", "7"), ("\"a\" == \"a\"", "true"), ("5 > 7 or 2 <= 2", "true"), ("7/2", "3.5"),
            ("substr(\"abcdef\", 1, 3)", "bc"), ("unset(\"%%x%%\")", "true"), ("-2 + max(1, 4)", "2"), ("{$x} == 1", ""), ("1/0", "")] {
            assert_eq!(evaluate(e).to_string(), r, "{e}");
        }
    }
}
